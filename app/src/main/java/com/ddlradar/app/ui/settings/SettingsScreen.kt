package com.ddlradar.app.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ddlradar.app.BuildConfig
import com.ddlradar.app.data.backup.BackupManager
import com.ddlradar.app.data.db.RawNotificationLogEntity
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.ParseRoutingMode
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.prefs.AiConfig
import com.ddlradar.app.data.prefs.AppSettings
import com.ddlradar.app.data.prefs.ReminderSettings
import com.ddlradar.app.data.prefs.SettingsRepository
import com.ddlradar.app.data.prefs.UpdateConfig
import com.ddlradar.app.data.prefs.UpdateSourceMode
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.parser.ExtractionOutcome
import com.ddlradar.app.parser.HashingUtils
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.reminder.NotificationHelper
import com.ddlradar.app.reminder.PermissionHelper
import com.ddlradar.app.reminder.UrgentReminderActivity
import com.ddlradar.app.ui.common.AppUpdateDialog
import com.ddlradar.app.ui.common.CountdownFormatter
import com.ddlradar.app.ui.common.NotificationOnboardingDialog
import com.ddlradar.app.update.UpdateCheckResult
import com.ddlradar.app.update.UpdateReleaseInfo
import com.ddlradar.app.widget.WidgetRefresher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenPlatformManager: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val platforms by container.platformRepository.observeAll().collectAsState(initial = emptyList())

    // Permission states refreshed on resume
    var permTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permTick++ }

    var backupStatusText by remember { mutableStateOf<String?>(null) }
    var simStatusText by remember { mutableStateOf<String?>(null) }
    var isSimulating by remember { mutableStateOf(false) }

    // Editable OTA Update form state
    var updateFormInit by remember { mutableStateOf(false) }
    var updateSourceMode by remember { mutableStateOf(settings.updateConfig.sourceMode) }
    var updateCustomUrl by remember { mutableStateOf(settings.updateConfig.customManifestUrl) }
    var updateGithubRepo by remember { mutableStateOf(settings.updateConfig.githubRepo) }
    var updateGithubMirror by remember { mutableStateOf(settings.updateConfig.githubMirrorPrefix) }
    var updateAutoCheck by remember { mutableStateOf(settings.updateConfig.autoCheckOnStart) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var pendingUpdateRelease by remember { mutableStateOf<UpdateReleaseInfo?>(null) }
    var showUpdateFormatHelp by remember { mutableStateOf(false) }

    LaunchedEffect(settings.updateConfig) {
        if (!updateFormInit) {
            updateSourceMode = settings.updateConfig.sourceMode
            updateCustomUrl = settings.updateConfig.customManifestUrl
            updateGithubRepo = settings.updateConfig.githubRepo
            updateGithubMirror = settings.updateConfig.githubMirrorPrefix
            updateAutoCheck = settings.updateConfig.autoCheckOnStart
            updateFormInit = true
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val jsonStr = BackupManager.exportToJson(container)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonStr.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("无法写入目标文件")
                }
            }
            if (result.isSuccess) {
                backupStatusText = "备份已导出成功，可在换机或重装后一键恢复。"
                Toast.makeText(context, "本地 JSON 备份导出成功", Toast.LENGTH_SHORT).show()
            } else {
                backupStatusText = "导出失败：${result.exceptionOrNull()?.message}"
                Toast.makeText(context, "导出失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readResult = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("无法读取所选备份文件")
                }
            }
            if (readResult.isFailure) {
                backupStatusText = "读取失败：${readResult.exceptionOrNull()?.message}"
                return@launch
            }
            val restoreResult = BackupManager.importFromJson(container, readResult.getOrThrow())
            restoreResult.fold(
                onSuccess = { summary ->
                    backupStatusText = "恢复成功：同步 ${summary.syncedPlatforms} 个平台，导入 ${summary.importedTasks} 条任务（跳过重复 ${summary.skippedDuplicateTasks} 条），并已重排全部闹钟。"
                    Toast.makeText(context, "备份恢复成功（导入 ${summary.importedTasks} 条任务）", Toast.LENGTH_SHORT).show()
                },
                onFailure = { err ->
                    backupStatusText = "解析备份失败：${err.message}"
                    Toast.makeText(context, "备份文件格式无效", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    val listenerGranted = remember(permTick) { PermissionHelper.isNotificationListenerEnabled(context) }
    val postNotifGranted = remember(permTick) { PermissionHelper.isPostNotificationsGranted(context) }
    val exactAlarmGranted = remember(permTick) { PermissionHelper.canScheduleExactAlarms(context) }
    val fullScreenGranted = remember(permTick) { PermissionHelper.canUseFullScreenIntent(context) }
    val batteryIgnored = remember(permTick) { PermissionHelper.isIgnoringBatteryOptimizations(context) }

    // Editable AI form state
    var formInit by remember { mutableStateOf(false) }
    var presetId by remember { mutableStateOf(settings.aiConfig.presetId) }
    var baseUrl by remember { mutableStateOf(settings.aiConfig.baseUrl) }
    var apiKey by remember { mutableStateOf(settings.aiConfig.apiKey) }
    var modelName by remember { mutableStateOf(settings.aiConfig.modelName) }
    var routingMode by remember { mutableStateOf(settings.aiConfig.routingMode) }
    var useJsonFormat by remember { mutableStateOf(settings.aiConfig.useJsonResponseFormat) }
    var showApiKey by remember { mutableStateOf(false) }
    var testingConnection by remember { mutableStateOf(false) }
    var testResultText by remember { mutableStateOf<String?>(null) }

    var chatWhitelist by remember { mutableStateOf(settings.chatWhitelistKeywords) }
    var showGuideDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings) {
        if (!formInit) {
            presetId = settings.aiConfig.presetId
            baseUrl = settings.aiConfig.baseUrl
            apiKey = settings.aiConfig.apiKey
            modelName = settings.aiConfig.modelName
            routingMode = settings.aiConfig.routingMode
            useJsonFormat = settings.aiConfig.useJsonResponseFormat
            chatWhitelist = settings.chatWhitelistKeywords
            formInit = true
        }
    }

    val appCount = platforms.count { it.type == PlatformType.NATIVE_APP && it.isEnabled }
    val webCount = platforms.count { it.type == PlatformType.WEBSITE && it.isEnabled }
    val miniCount = platforms.count { it.type == PlatformType.MINI_PROGRAM && it.isEnabled }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置与防漏自检", fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Permission & Keep-alive self-check
            SettingsSectionCard(title = "Android 防漏权限与保活自检") {
                PermissionRow(
                    title = "系统通知监听权（核心）",
                    desc = "用于自动读取学习通/雨课堂/微信/QQ 通知并保留一键跳转",
                    granted = listenerGranted,
                    onFix = { context.startActivity(PermissionHelper.notificationListenerSettingsIntent()) }
                )
                HorizontalDivider()
                PermissionRow(
                    title = "通知发送权限",
                    desc = "允许发送 DDL 提醒与新任务自动捕获通知",
                    granted = postNotifGranted,
                    onFix = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            context.startActivity(PermissionHelper.appNotificationSettingsIntent(context))
                        }
                    }
                )
                HorizontalDivider()
                PermissionRow(
                    title = "精确闹钟权限",
                    desc = "穿透 Doze 省电模式，确保临期强提醒准点触发",
                    granted = exactAlarmGranted,
                    onFix = { context.startActivity(PermissionHelper.exactAlarmSettingsIntent(context)) }
                )
                HorizontalDivider()
                PermissionRow(
                    title = "全屏强提醒权限",
                    desc = "允许临近截止时在锁屏/息屏状态直接弹出全屏提醒页",
                    granted = fullScreenGranted,
                    onFix = { context.startActivity(PermissionHelper.fullScreenIntentSettings(context)) }
                )
                HorizontalDivider()
                PermissionRow(
                    title = "忽略电池优化（国产机推荐）",
                    desc = "防止后台被系统清理导致通知监听中断",
                    granted = batteryIgnored,
                    onFix = {
                        runCatching { context.startActivity(PermissionHelper.batteryOptimizationIntent(context)) }
                    }
                )
                HorizontalDivider()
                OutlinedButton(
                    onClick = { showGuideDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("查看「开启常用平台系统通知」完整指引（学习通/雨课堂/微信/QQ 等）")
                }
            }

            // 2. Custom Platforms & Chat Filter
            SettingsSectionCard(title = "全平台接入（App / 网页 / 小程序）") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("管理内置与自定义平台", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "已启用：$appCount 个 App · $webCount 个网页 · $miniCount 个小程序",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(onClick = onOpenPlatformManager) {
                        Text("去管理")
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = chatWhitelist,
                    onValueChange = { chatWhitelist = it },
                    label = { Text("微信/QQ 课程群白名单关键词（逗号分隔）") },
                    supportingText = { Text("包含这些词的群聊/通知优先放行，其余私聊直接本地拦截") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            container.settingsRepository.saveChatWhitelistKeywords(chatWhitelist)
                            Toast.makeText(context, "已保存群聊白名单关键词", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("保存白名单关键词")
                }
            }

            // 3. Custom AI API Configuration
            SettingsSectionCard(title = "自定义 AI 解析引擎（OpenAI 兼容 API）") {
                Text("快速填入主流厂商模板（只需填写你自己的 API Key）", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SettingsRepository.AI_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = presetId == preset.id,
                            onClick = {
                                presetId = preset.id
                                if (preset.baseUrl.isNotBlank()) baseUrl = preset.baseUrl
                                if (preset.defaultModel.isNotBlank()) modelName = preset.defaultModel
                                useJsonFormat = preset.supportsJsonFormat
                            },
                            label = { Text(preset.displayName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("API Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key（Android Keystore AES-256 加密存储）") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "切换显示"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("模型名称（如 deepseek-chat / qwen-plus / gemini-2.5-flash）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("解析路由策略", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ParseRoutingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = routingMode == mode,
                            onClick = { routingMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Text(
                    text = routingMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("启用 JSON 严格输出模式（response_format）", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = useJsonFormat, onCheckedChange = { useJsonFormat = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                container.settingsRepository.saveAiConfig(
                                    AiConfig(
                                        presetId = presetId,
                                        baseUrl = baseUrl,
                                        apiKey = apiKey,
                                        modelName = modelName,
                                        routingMode = routingMode,
                                        useJsonResponseFormat = useJsonFormat
                                    )
                                )
                                Toast.makeText(context, "AI 配置已加密保存", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("保存配置")
                    }

                    OutlinedButton(
                        enabled = !testingConnection,
                        onClick = {
                            scope.launch {
                                testingConnection = true
                                testResultText = null
                                val cfg = AiConfig(
                                    presetId = presetId,
                                    baseUrl = baseUrl,
                                    apiKey = apiKey,
                                    modelName = modelName,
                                    routingMode = routingMode,
                                    useJsonResponseFormat = useJsonFormat
                                )
                                val res = container.aiParserClient.testConnection(cfg)
                                testResultText = res.fold(
                                    onSuccess = { it },
                                    onFailure = { "连接失败：${it.message}" }
                                )
                                testingConnection = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        if (testingConnection) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("测试连通性")
                        }
                    }
                }

                if (testResultText != null) {
                    Text(
                        text = testResultText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testResultText!!.startsWith("连接成功")) Color(0xFF059669) else MaterialTheme.colorScheme.error
                    )
                }
            }

            // 4. Reminder Defaults & Desktop Widgets
            SettingsSectionCard(title = "临期强提醒策略与桌面小组件") {
                val reminder = settings.reminderSettings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("全局开启临期全屏强提醒", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = reminder.globalStrongReminderEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.saveReminderSettings(
                                    reminder.copy(globalStrongReminderEnabled = enabled)
                                )
                                val count = container.reminderScheduler.rebuildAllActiveTaskAlarms()
                                if (count > 0) {
                                    Toast.makeText(context, "已同步重排 $count 条待办提醒", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("自动捕获新 DDL 时发出静默提示", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = reminder.notifyOnAutoCapture,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.saveReminderSettings(
                                    reminder.copy(notifyOnAutoCapture = enabled)
                                )
                            }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("点击任务卡片直接跳转作业页", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "开启后点看板卡片与桌面小组件即直达作业页；点卡片编辑图标可进详情",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.tapCardDirectJump,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.setTapCardDirectJump(enabled)
                            }
                        }
                    )
                }

                Text("默认多阶段提醒节点", style = MaterialTheme.typography.labelMedium)
                val allCandidateOffsets = listOf(2880, 1440, 720, 360, 120, 60, 30)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allCandidateOffsets.forEach { offset ->
                        val selected = offset in reminder.defaultOffsetsMinutes
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) {
                                    (reminder.defaultOffsetsMinutes - offset).ifEmpty { listOf(60) }
                                } else {
                                    (reminder.defaultOffsetsMinutes + offset).sortedDescending()
                                }
                                scope.launch {
                                    container.settingsRepository.saveReminderSettings(
                                        ReminderSettings(
                                            defaultOffsetsMinutes = next,
                                            strongReminderThresholdMinutes = reminder.strongReminderThresholdMinutes,
                                            globalStrongReminderEnabled = reminder.globalStrongReminderEnabled,
                                            notifyOnAutoCapture = reminder.notifyOnAutoCapture
                                        )
                                    )
                                    val count = container.reminderScheduler.rebuildAllActiveTaskAlarms()
                                    if (count > 0) {
                                        Toast.makeText(context, "已按新节点重排 $count 条待办闹钟", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            label = { Text(CountdownFormatter.formatOffsetLabel(offset)) }
                        )
                    }
                }

                Text(
                    "强提醒升级阈值：距截止 ≤ ${CountdownFormatter.formatOffsetLabel(reminder.strongReminderThresholdMinutes).removePrefix("提前 ")} 内的节点自动升级为全屏闹钟强提醒",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(30, 60, 120, 360).forEach { threshold ->
                        FilterChip(
                            selected = reminder.strongReminderThresholdMinutes == threshold,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.saveReminderSettings(
                                        reminder.copy(strongReminderThresholdMinutes = threshold)
                                    )
                                    val count = container.reminderScheduler.rebuildAllActiveTaskAlarms()
                                    if (count > 0) {
                                        Toast.makeText(context, "已按新阈值重排 $count 条待办闹钟", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            label = { Text("≤ ${CountdownFormatter.formatOffsetLabel(threshold).removePrefix("提前 ")}") }
                        )
                    }
                }

                HorizontalDivider()

                Text("桌面小组件指引", style = MaterialTheme.typography.titleSmall)
                Text(
                    "长按手机桌面空白处 → 添加小组件 → 搜索「拾刻」，可添加 4×2 倒计时看板或 2×2 最急任务聚焦小组件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            WidgetRefresher.refreshAll(context)
                            Toast.makeText(context, "已触发桌面小组件立即刷新", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("立即刷新桌面小组件")
                }
            }

            // 5. Built-in Simulation Test Lab
            SettingsSectionCard(title = "防漏测试台（一键模拟验证）") {
                Text(
                    "无需等待老师发真实通知，可立即模拟一条学习通作业通知走完「解析 → 入库 → 通知提示 → 闹钟编排」全流程，或直接测试临期全屏强提醒效果。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        enabled = !isSimulating,
                        onClick = {
                            scope.launch {
                                isSimulating = true
                                simStatusText = null
                                val now = System.currentTimeMillis()
                                val simTitle = "作业通知"
                                val simContent = "【作业通知】《概率论与数理统计》第5章随堂习题，请于明天23:59前提交至学习通作业区，要求上传清晰PDF。"
                                val allPlatforms = container.platformRepository.getAll()
                                val snap = container.settingsRepository.getSettingsSnapshot()
                                val msg = IncomingMessage(
                                    packageName = "com.chaoxing.mobile",
                                    appLabel = "学习通（模拟）",
                                    title = simTitle,
                                    content = simContent,
                                    postedAtMillis = now
                                )
                                val outcome = container.extractionPipeline.extract(msg, allPlatforms, snap)
                                when (outcome) {
                                    is ExtractionOutcome.Success -> {
                                        val cand = outcome.candidate
                                        val (taskId, decision) = container.taskRepository.upsertCapturedTask(
                                            cand.task,
                                            cand.isExtensionUpdate
                                        )
                                        container.taskRepository.insertRawLog(
                                            RawNotificationLogEntity(
                                                packageName = "com.chaoxing.mobile",
                                                appLabel = "学习通（模拟）",
                                                title = simTitle,
                                                content = simContent,
                                                postedAtMillis = now,
                                                contentHash = HashingUtils.sha256("sim|$now|$simContent"),
                                                decision = decision,
                                                rejectReason = "模拟测试：${cand.summaryNote}",
                                                linkedTaskId = taskId
                                            )
                                        )
                                        val saved = container.taskRepository.getTaskById(taskId)
                                        if (saved != null) {
                                            container.notificationHelper.showAutoCapturedNotification(saved, decision == LogDecision.UPDATED)
                                        }
                                        simStatusText = "模拟捕获成功（${decision.label}）：已将「${cand.task.courseName} · ${cand.task.title}」写入看板与收件箱日志。"
                                    }
                                    is ExtractionOutcome.Failed -> {
                                        simStatusText = "模拟测试异常：${outcome.reason}"
                                    }
                                    is ExtractionOutcome.RejectedByAi -> {
                                        simStatusText = "被 AI 过滤：${outcome.reason}"
                                    }
                                    is ExtractionOutcome.RejectedByNoise -> {
                                        simStatusText = "被预筛拦截：${outcome.reason}"
                                    }
                                }
                                isSimulating = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("模拟捕获通知")
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val nextTask = container.taskRepository.getActiveTasksSync().firstOrNull()
                                if (nextTask == null) {
                                    Toast.makeText(context, "当前无待办任务，请先点击左侧「模拟捕获通知」", Toast.LENGTH_SHORT).show()
                                } else {
                                    val intent = Intent(context, UrgentReminderActivity::class.java).apply {
                                        putExtra(NotificationHelper.EXTRA_TASK_ID, nextTask.id)
                                    }
                                    context.startActivity(intent)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("测试全屏强提醒")
                    }
                }
                if (simStatusText != null) {
                    Text(
                        text = simStatusText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF059669)
                    )
                }
            }

            // 6. Local JSON Backup & Restore
            SettingsSectionCard(title = "本地数据备份与换机恢复") {
                Text(
                    "导出/导入你的自定义网页、小程序平台、全部 DDL 任务与提醒偏好（为保护隐私，不导出加密的 AI API Key）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val dateTag = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                            exportBackupLauncher.launch("shike-backup-$dateTag.json")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导出 JSON 备份")
                    }
                    OutlinedButton(
                        onClick = {
                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导入恢复")
                    }
                }
                if (backupStatusText != null) {
                    Text(
                        text = backupStatusText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 7. In-App OTA Online Update
            SettingsSectionCard(title = "应用在线更新（当前 v${BuildConfig.VERSION_NAME}）") {
                Text(
                    "支持 GitHub Releases 或自定义 JSON / 电脑局域网直连更新，应用内进度条下载并校验 SHA-256 后自动调起系统安装。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UpdateSourceMode.entries.forEach { mode ->
                        FilterChip(
                            selected = updateSourceMode == mode,
                            onClick = { updateSourceMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }

                if (updateSourceMode == UpdateSourceMode.CUSTOM_JSON) {
                    OutlinedTextField(
                        value = updateCustomUrl,
                        onValueChange = { updateCustomUrl = it },
                        label = { Text("更新清单 URL（update.json）") },
                        placeholder = { Text("如 http://192.168.1.5:8765/update.json 或 https://.../update.json") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = updateGithubRepo,
                        onValueChange = { updateGithubRepo = it },
                        label = { Text("GitHub 仓库（默认已绑定 Luoye507/shike）") },
                        placeholder = { Text("如 Luoye507/shike") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = updateGithubMirror,
                        onValueChange = { updateGithubMirror = it },
                        label = { Text("下载加速代理前缀（选填，国内网络推荐）") },
                        placeholder = { Text("如 https://ghfast.top/ 或留空直连 GitHub") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "直连 GitHub" to "",
                            "加速 ghfast.top" to "https://ghfast.top/",
                            "加速 gh-proxy.com" to "https://gh-proxy.com/"
                        ).forEach { (label, prefix) ->
                            FilterChip(
                                selected = updateGithubMirror.trim().trimEnd('/') == prefix.trimEnd('/'),
                                onClick = { updateGithubMirror = prefix },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("启动 App 时自动静默检查更新", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = updateAutoCheck,
                        onCheckedChange = { enabled ->
                            updateAutoCheck = enabled
                            scope.launch {
                                container.settingsRepository.saveUpdateConfig(
                                    UpdateConfig(
                                        sourceMode = updateSourceMode,
                                        customManifestUrl = updateCustomUrl.trim(),
                                        githubRepo = updateGithubRepo.trim(),
                                        githubMirrorPrefix = updateGithubMirror.trim(),
                                        autoCheckOnStart = enabled,
                                        ignoredVersionCode = settings.updateConfig.ignoredVersionCode
                                    )
                                )
                            }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                container.settingsRepository.saveUpdateConfig(
                                    UpdateConfig(
                                        sourceMode = updateSourceMode,
                                        customManifestUrl = updateCustomUrl.trim(),
                                        githubRepo = updateGithubRepo.trim(),
                                        githubMirrorPrefix = updateGithubMirror.trim(),
                                        autoCheckOnStart = updateAutoCheck,
                                        ignoredVersionCode = 0
                                    )
                                )
                                Toast.makeText(context, "更新源配置已保存", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("保存配置")
                    }

                    Button(
                        enabled = !isCheckingUpdate,
                        onClick = {
                            scope.launch {
                                isCheckingUpdate = true
                                updateStatusText = null
                                val cfg = UpdateConfig(
                                    sourceMode = updateSourceMode,
                                    customManifestUrl = updateCustomUrl.trim(),
                                    githubRepo = updateGithubRepo.trim(),
                                    githubMirrorPrefix = updateGithubMirror.trim(),
                                    autoCheckOnStart = updateAutoCheck,
                                    ignoredVersionCode = 0
                                )
                                container.settingsRepository.saveUpdateConfig(cfg)
                                when (val res = container.appUpdateManager.checkForUpdate(cfg)) {
                                    is UpdateCheckResult.Available -> {
                                        updateStatusText = "发现新版本 v${res.release.versionName}！"
                                        pendingUpdateRelease = res.release
                                    }
                                    is UpdateCheckResult.UpToDate -> {
                                        updateStatusText = "当前已是最新版本（v${res.currentVersionName} · Build ${res.currentVersionCode}）"
                                        Toast.makeText(context, "当前已是最新版本", Toast.LENGTH_SHORT).show()
                                    }
                                    is UpdateCheckResult.NotConfigured -> {
                                        updateStatusText = "请先填写 update.json 地址或 GitHub 仓库后再检查更新"
                                    }
                                    is UpdateCheckResult.Error -> {
                                        updateStatusText = "检查失败：${res.message}"
                                    }
                                }
                                isCheckingUpdate = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("立即检查更新")
                    }
                }

                if (updateStatusText != null) {
                    Text(
                        text = updateStatusText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (updateStatusText!!.startsWith("检查失败") || updateStatusText!!.startsWith("请先")) {
                            MaterialTheme.colorScheme.error
                        } else {
                            Color(0xFF059669)
                        }
                    )
                }

                TextButton(
                    onClick = { showUpdateFormatHelp = !showUpdateFormatHelp }
                ) {
                    Text(if (showUpdateFormatHelp) "收起更新源格式与局域网推送说明" else "查看 update.json 格式 / 电脑局域网直连更新说明")
                }

                if (showUpdateFormatHelp) {
                    Text(
                        text = """
                            1. 电脑局域网免数据线更新：每次打包都会在 outputs/apk/debug/ 自动生成 update.json 与 APK；在电脑运行 scripts/serve-ota.ps1，把输出的 http://电脑IP:8765/update.json 填入上方即可一键 Wi-Fi 更新。
                            2. 云端静态托管（Gitee/Cloudflare Pages/OSS）：把 update.json 和对应 APK 放在同一目录，apkUrl 支持直接写相对文件名（如 "拾刻-v1.4.0.apk"）。
                            3. GitHub Releases：只需新建 Release 并上传 .apk 附件（Tag 如 v1.4.0），即可自动识别更新。
                        """.trimIndent(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    pendingUpdateRelease?.let { release ->
        AppUpdateDialog(
            release = release,
            updateManager = container.appUpdateManager,
            onDismiss = { pendingUpdateRelease = null },
            onSkipVersion = { versionCode ->
                scope.launch {
                    container.settingsRepository.setIgnoredUpdateVersion(versionCode)
                }
            }
        )
    }

    if (showGuideDialog) {
        NotificationOnboardingDialog(
            platforms = platforms,
            onOpenPlatformManager = {
                showGuideDialog = false
                onOpenPlatformManager()
            },
            onDismissLater = { showGuideDialog = false },
            onConfirmDone = {
                showGuideDialog = false
                scope.launch { container.settingsRepository.setNotificationGuideCompleted(true) }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    desc: String,
    granted: Boolean,
    onFix: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (granted) Color(0xFF16A34A) else Color(0xFFD97706)
            )
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (granted) {
            Text(
                "已开启",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF16A34A),
                fontWeight = FontWeight.SemiBold
            )
        } else {
            TextButton(onClick = onFix) {
                Text("去开启")
            }
        }
    }
}
