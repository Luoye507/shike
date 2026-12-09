package com.ddlradar.app.ui.detail

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.model.TaskType
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.reminder.NotificationHelper
import com.ddlradar.app.reminder.UrgentReminderActivity
import com.ddlradar.app.service.CalendarSyncHelper
import com.ddlradar.app.service.HomeworkPortalPresets
import com.ddlradar.app.service.SourceJumpRouter
import com.ddlradar.app.ui.common.CountdownFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailScreen(
    taskId: Long,
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val task by container.taskRepository.observeTaskById(taskId).collectAsState(initial = null)
    val alarms by container.taskRepository.observeAlarmsForTask(taskId).collectAsState(initial = emptyList())
    val platforms by container.platformRepository.observeAll().collectAsState(initial = emptyList())

    var initialized by remember(taskId) { mutableStateOf(false) }
    var courseName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var taskType by remember { mutableStateOf(TaskType.HOMEWORK) }
    var selectedPlatformId by remember { mutableStateOf<Long?>(null) }
    var deadlineMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var location by remember { mutableStateOf("") }
    var requirement by remember { mutableStateOf("") }
    var sourceUrl by remember { mutableStateOf("") }
    var sourceChatName by remember { mutableStateOf("") }
    var strongReminder by remember { mutableStateOf(true) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var nowMillis by remember(deadlineMillis) { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(task) {
        val current = task
        if (current != null && !initialized) {
            courseName = current.courseName
            title = current.title
            taskType = current.taskType
            selectedPlatformId = current.platformId
            deadlineMillis = current.deadlineEpochMillis
            location = current.locationOrPlatform
            requirement = current.submissionRequirement
            sourceUrl = current.sourceUrl
            sourceChatName = current.sourceChatName
            strongReminder = current.strongReminderEnabled
            initialized = true
        }
    }

    LaunchedEffect(deadlineMillis) {
        while (true) {
            val now = System.currentTimeMillis()
            nowMillis = now
            val delayMs = CountdownFormatter.nextRefreshDelayMillis(deadlineMillis, now) ?: break
            delay(delayMs)
        }
    }

    val currentTask = task
    val boundPlatform = remember(platforms, selectedPlatformId) {
        platforms.firstOrNull { it.id == selectedPlatformId }
    }
    val hasUnsavedChanges = initialized && currentTask != null && (
        courseName.trim() != currentTask.courseName ||
            title.trim() != currentTask.title ||
            taskType != currentTask.taskType ||
            selectedPlatformId != currentTask.platformId ||
            deadlineMillis != currentTask.deadlineEpochMillis ||
            location.trim() != currentTask.locationOrPlatform ||
            requirement.trim() != currentTask.submissionRequirement ||
            sourceUrl.trim() != currentTask.sourceUrl ||
            sourceChatName.trim() != currentTask.sourceChatName ||
            strongReminder != currentTask.strongReminderEnabled
        )

    val saveCurrentTask: () -> Unit = {
        val target = currentTask
        if (target != null) {
            scope.launch {
                val p = boundPlatform
                val updated = target.copy(
                    platformId = p?.id ?: target.platformId,
                    courseName = courseName.trim().ifBlank { "未分类课程" },
                    title = title.trim().ifBlank { target.title },
                    taskType = taskType,
                    deadlineEpochMillis = deadlineMillis,
                    isDeadlineConfirmed = true,
                    locationOrPlatform = location.trim(),
                    submissionRequirement = requirement.trim(),
                    sourcePlatformName = p?.name ?: target.sourcePlatformName,
                    sourcePlatformType = p?.type ?: target.sourcePlatformType,
                    sourcePackageName = p?.effectiveHostPackage()?.ifBlank { target.sourcePackageName } ?: target.sourcePackageName,
                    sourceMiniProgramHost = p?.hostApp ?: MiniProgramHost.NONE,
                    sourceUrl = sourceUrl.trim(),
                    sourceChatName = sourceChatName.trim(),
                    strongReminderEnabled = strongReminder,
                    status = if (target.status == TaskStatus.NEEDS_REVIEW) TaskStatus.PENDING else target.status
                )
                container.taskRepository.saveTask(updated)
                Toast.makeText(context, "已保存修改并更新提醒", Toast.LENGTH_SHORT).show()
                onBack()
            }
        }
    }

    val handleBackPress: () -> Unit = {
        if (hasUnsavedChanges) showDiscardConfirm = true else onBack()
    }

    BackHandler(enabled = hasUnsavedChanges) {
        showDiscardConfirm = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = { Text("DDL 详情与编辑", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = handleBackPress) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (currentTask != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "删除")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (currentTask == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("正在加载或任务不存在…")
            }
            return@Scaffold
        }

        val urgency = CountdownFormatter.urgencyLevel(deadlineMillis, nowMillis)
        val isDark = isSystemInDarkTheme()
        val previewTask = currentTask.copy(
            sourceUrl = sourceUrl.trim(),
            sourceChatName = sourceChatName.trim()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = urgency.color.copy(alpha = if (isDark) 0.18f else 0.11f)
                ),
                border = BorderStroke(1.dp, urgency.color.copy(alpha = if (isDark) 0.42f else 0.28f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${urgency.label} · ${CountdownFormatter.formatLiveCountdown(deadlineMillis, nowMillis)}",
                        style = MaterialTheme.typography.titleLarge,
                        color = urgency.color,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "跳转能力：${SourceJumpRouter.describeJumpCapability(previewTask, boundPlatform)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (sourceChatName.isNotBlank()) {
                        Text(
                            text = "来源群聊/联系人：$sourceChatName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val webHomeworkUrl = SourceJumpRouter.resolveWebHomeworkUrl(previewTask, boundPlatform)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                SourceJumpRouter.jumpToTask(context, previewTask, boundPlatform)
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("去写作业")
                        }
                        if (webHomeworkUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    SourceJumpRouter.openWebHomeworkPortal(context, previewTask, boundPlatform)
                                }
                            ) {
                                Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("网页作业页")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                CalendarSyncHelper.syncTaskToSystemCalendar(
                                    context,
                                    currentTask.copy(
                                        courseName = courseName.trim().ifBlank { currentTask.courseName },
                                        title = title.trim().ifBlank { currentTask.title },
                                        deadlineEpochMillis = deadlineMillis,
                                        locationOrPlatform = location.trim(),
                                        submissionRequirement = requirement.trim(),
                                        sourceUrl = sourceUrl.trim()
                                    )
                                )
                            }
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("同步日历")
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(context, UrgentReminderActivity::class.java).apply {
                                    putExtra(NotificationHelper.EXTRA_TASK_ID, currentTask.id)
                                }
                                context.startActivity(intent)
                            }
                        ) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("预览强提醒")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = courseName,
                onValueChange = { courseName = it },
                label = { Text("课程名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("任务标题") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("任务类型", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TaskType.entries.forEach { t ->
                    FilterChip(
                        selected = taskType == t,
                        onClick = { taskType = t },
                        label = { Text(t.label) }
                    )
                }
            }

            Text("绑定平台（App / 网页 / 小程序）", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                platforms.filter { it.isEnabled }.forEach { p ->
                    FilterChip(
                        selected = selectedPlatformId == p.id,
                        onClick = {
                            selectedPlatformId = p.id
                            if (sourceUrl.isBlank() && p.targetUrlOrScheme.isNotBlank()) {
                                sourceUrl = p.targetUrlOrScheme
                            }
                        },
                        label = { Text("${p.name}(${p.type.label})") }
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    val cal = Calendar.getInstance().apply { timeInMillis = deadlineMillis }
                    DatePickerDialog(
                        context,
                        { _, y, m, d ->
                            TimePickerDialog(
                                context,
                                { _, h, min ->
                                    val picked = Calendar.getInstance().apply { set(y, m, d, h, min, 0) }
                                    deadlineMillis = picked.timeInMillis
                                },
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE),
                                true
                            ).show()
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    ).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("截止时间：${CountdownFormatter.formatDeadlineFull(deadlineMillis)}")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val endOfDayOffset: (Long) -> Long = { plusDays ->
                    ZonedDateTime.now(ZoneId.systemDefault())
                        .plusDays(plusDays)
                        .withHour(23).withMinute(59).withSecond(0).withNano(0)
                        .toInstant().toEpochMilli()
                }
                AssistChip(
                    onClick = { deadlineMillis = endOfDayOffset(0) },
                    label = { Text("今晚 23:59", style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = { deadlineMillis = endOfDayOffset(1) },
                    label = { Text("明晚 23:59", style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = { deadlineMillis = endOfDayOffset(2) },
                    label = { Text("后天 23:59", style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = { deadlineMillis += 24 * 3_600_000L },
                    label = { Text("延后 1 天", style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = { deadlineMillis += 3 * 24 * 3_600_000L },
                    label = { Text("延后 3 天", style = MaterialTheme.typography.labelSmall) }
                )
            }

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("提交地点 / 平台位置") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = requirement,
                onValueChange = { requirement = it },
                label = { Text("提交要求（文件格式、命名、字数等）") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (boundPlatform?.isChatApp == true || sourceChatName.isNotBlank()) {
                OutlinedTextField(
                    value = sourceChatName,
                    onValueChange = { sourceChatName = it },
                    label = { Text("来源课程群名 / 联系人（直达时优先复制搜索）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = sourceUrl,
                onValueChange = { sourceUrl = it },
                label = { Text("作业页面直达链接 / 小程序短链 / URL Scheme") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HomeworkPortalPresets.QUICK_URL_PRESETS.forEach { preset ->
                    AssistChip(
                        onClick = { sourceUrl = preset.webHomeworkUrl },
                        label = { Text("填 ${preset.label}", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("开启临期强提醒", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "截止前将触发全屏强提醒与闹钟响铃",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = strongReminder, onCheckedChange = { strongReminder = it })
            }

            if (alarms.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("已编排提醒节点", style = MaterialTheme.typography.labelLarge)
                        alarms.forEach { alarm ->
                            val tag = if (alarm.isStrongAlarm) "【强提醒】" else "【通知】"
                            val state = if (alarm.isFired) "已触发" else "待触发"
                            Text(
                                text = "$tag ${CountdownFormatter.formatOffsetLabel(alarm.offsetMinutes)} · ${CountdownFormatter.formatDeadlineShort(alarm.triggerAtMillis)} ($state)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (currentTask.rawMessage.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "原始消息溯源（${currentTask.parseSource.label}）",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(currentTask.rawMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = saveCurrentTask,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("保存修改")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            if (currentTask.status == TaskStatus.COMPLETED) {
                                container.taskRepository.reopenTask(currentTask.id)
                            } else {
                                container.taskRepository.markCompleted(currentTask.id)
                            }
                            onBack()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (currentTask.status == TaskStatus.COMPLETED) "恢复待办" else "标记完成")
                }
            }
        }
    }

    if (showDeleteConfirm && currentTask != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除这条 DDL？", fontWeight = FontWeight.Bold) },
            text = { Text("删除「${currentTask.courseName} · ${currentTask.title}」后将同步取消全部提醒且无法撤销。") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            container.taskRepository.deleteTask(currentTask.id)
                            Toast.makeText(context, "已删除任务", Toast.LENGTH_SHORT).show()
                            onBack()
                        }
                    }
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("有尚未保存的修改", fontWeight = FontWeight.Bold) },
            text = { Text("是否保存本次对任务信息的编辑后再离开？") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirm = false
                        saveCurrentTask()
                    }
                ) {
                    Text("保存并退出")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showDiscardConfirm = false
                            onBack()
                        }
                    ) {
                        Text("放弃修改", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { showDiscardConfirm = false }) {
                        Text("继续编辑")
                    }
                }
            }
        )
    }
}
