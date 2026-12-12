package com.ddlradar.app.ui.settings

import android.Manifest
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ddlradar.app.data.backup.BackupManager
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.prefs.AppSettings
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.reminder.DailyDigestScheduler
import com.ddlradar.app.reminder.PermissionHelper
import com.ddlradar.app.ui.common.ExpandableSection
import com.ddlradar.app.ui.common.NotificationOnboardingDialog
import com.ddlradar.app.widget.WidgetRefresher
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    settings: AppSettings,
    platforms: List<PlatformConfigEntity>,
    onOpenPlatformManager: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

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

    var chatWhitelist by rememberSaveable(settings.chatWhitelistKeywords) { mutableStateOf(settings.chatWhitelistKeywords) }
    var showGuideDialog by remember { mutableStateOf(false) }

    val appCount = platforms.count { it.type == PlatformType.NATIVE_APP && it.isEnabled }
    val webCount = platforms.count { it.type == PlatformType.WEBSITE && it.isEnabled }
    val miniCount = platforms.count { it.type == PlatformType.MINI_PROGRAM && it.isEnabled }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = { Text("设置") }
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
            ExpandableSection("通知与权限", "自动捕获、精确闹钟和权限检查", Icons.Rounded.NotificationsActive) {
                PermissionRow(
                    title = "读取通知",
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
                    desc = "允许系统按指定时间触发提醒",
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
                    title = "忽略电池优化",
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
                    Text("查看通知设置指引")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val now = System.currentTimeMillis()
                            val sampleMessage = IncomingMessage(
                                packageName = "com.chaoxing.mobile",
                                appLabel = "学习通",
                                title = "学习通作业提醒",
                                content = "【数据结构】第4次实验报告请在明晚23:59前提交至学习通，需上传PDF格式并按学号命名。",
                                postedAtMillis = now,
                                isManualInput = false
                            )
                            val result = container.capture.receive(sampleMessage)
                            Toast.makeText(context, result, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("模拟捕获作业通知")
                }
            }

            ExpandableSection("平台管理", "已启用 ${appCount + webCount + miniCount} 个平台 · 课程群白名单", Icons.Rounded.Apps) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("已启用平台", style = MaterialTheme.typography.titleSmall)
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
                    label = { Text("课程群关键词（逗号分隔）") },
                    supportingText = { Text("包含这些词的群聊/通知优先放行，其余私聊直接本地拦截") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                container.settingsRepository.saveChatWhitelistKeywords(chatWhitelist)
                                Toast.makeText(context, "已保存群聊白名单关键词", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("保存关键词")
                    }
                    TextButton(
                        onClick = {
                            chatWhitelist = AppSettings.DEFAULT_CHAT_WHITELIST
                            scope.launch {
                                container.settingsRepository.saveChatWhitelistKeywords(AppSettings.DEFAULT_CHAT_WHITELIST)
                                Toast.makeText(context, "已恢复默认白名单关键词", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("恢复默认")
                    }
                }
            }

            ReminderOptions(container, settings)
            ExpandableSection("每日早报", if (settings.dailyDigestEnabled) "每天 ${settings.dailyDigestHour}:00" else "已关闭",
                Icons.Rounded.Newspaper) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("每日 DDL 早报推送", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "每天定时汇总今天 / 明天截止与近期逾期任务，无任务时静默不打扰",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.dailyDigestEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.saveDailyDigest(enabled, settings.dailyDigestHour)
                                DailyDigestScheduler.apply(context, enabled, settings.dailyDigestHour)
                                Toast.makeText(
                                    context,
                                    if (enabled) "已开启每日 ${settings.dailyDigestHour}:00 DDL 早报" else "已关闭每日 DDL 早报",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }

                if (settings.dailyDigestEnabled) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(7, 8, 9, 12, 20).forEach { hour ->
                            FilterChip(
                                selected = settings.dailyDigestHour == hour,
                                onClick = {
                                    scope.launch {
                                        container.settingsRepository.saveDailyDigest(true, hour)
                                        DailyDigestScheduler.apply(context, true, hour)
                                        Toast.makeText(context, "早报时间已设为每日 ${hour}:00", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                label = { Text("${hour}:00") }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val posted = DailyDigestScheduler.postNow(context, force = true)
                                Toast.makeText(
                                    context,
                                    if (posted) "已发送今日早报通知，请下拉通知栏查看" else "今明两天暂无待办或近期逾期任务，早报将自动保持静默",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("预览今日早报")
                    }
                }
            }

            ExpandableSection("桌面小组件", "添加指引和手动刷新", Icons.Rounded.Widgets) {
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
                    Text("刷新小组件")
                }
            }

            ExpandableSection("备份与恢复", "导出或导入本地 JSON 文件", Icons.Rounded.Backup) {
                Text(
                    "导出/导入你的自定义网页、小程序平台、全部 DDL 任务与提醒偏好。",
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
                        Text("导出备份")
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

            UpdateSettings(container, settings.updateConfig)
        }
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
