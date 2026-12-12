package com.ddlradar.app.ui.detail

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.model.TaskType
import com.ddlradar.app.reminder.NotificationHelper
import com.ddlradar.app.reminder.UrgentReminderActivity
import com.ddlradar.app.service.CalendarSyncHelper
import com.ddlradar.app.service.HomeworkPortalPresets
import com.ddlradar.app.service.SourceJumpRouter
import com.ddlradar.app.ui.common.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskDetailScreen(
    model: TaskEditor, platforms: List<PlatformConfigEntity>, back: () -> Unit, onSaved: () -> Unit
) {
    val context = LocalContext.current
    val task = model.draft
    val isNew = task.id == 0L
    val platform = platforms.find { it.id == task.platformId }
    var discard by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val leave = { if (!model.busy) { if (model.dirty) discard = true else back() } }
    BackHandler { leave() }
    LaunchedEffect(model.saved) {
        model.saved?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            onSaved()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(if (isNew) "新建任务" else "任务详情") },
                navigationIcon = { ActionIcon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", leave) },
                actions = { if (!isNew) ActionIcon(Icons.Rounded.DeleteOutline, "删除任务") { delete = true } })
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp)) {
                model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                ActionButton(when {
                    isNew -> "添加任务"
                    task.status == TaskStatus.NEEDS_REVIEW -> "确认并保存"
                    else -> "保存修改"
                }, !model.busy && task.title.isNotBlank()) { model.save() }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(task.title, { model.edit(task.copy(title = it)) }, Modifier.fillMaxWidth(),
                label = { Text("任务标题") }, singleLine = true, placeholder = { Text("例如 提交实验报告") })
            OutlinedTextField(task.courseName, { model.edit(task.copy(courseName = it)) }, Modifier.fillMaxWidth(),
                label = { Text("课程（选填）") }, singleLine = true)
            DeadlineField(task.deadlineEpochMillis, task.isDeadlineConfirmed) {
                model.edit(task.copy(deadlineEpochMillis = it, isDeadlineConfirmed = true))
            }
            if (!isNew && task.status != TaskStatus.COMPLETED) LiveCountdown(task.deadlineEpochMillis)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("临期强提醒", Modifier.weight(1f))
                Switch(task.strongReminderEnabled, { model.edit(task.copy(strongReminderEnabled = it)) })
            }
            Box {
                OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("平台 · ${platform?.name ?: task.sourcePlatformName}", Modifier.weight(1f))
                    Icon(Icons.Rounded.KeyboardArrowDown, null)
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("不绑定平台") }, onClick = {
                        model.edit(task.bindPlatform(null)); menu = false
                    })
                    platforms.filter { it.isEnabled }.forEach { item ->
                        DropdownMenuItem(text = { Text(item.name) }, onClick = {
                            model.edit(task.bindPlatform(item))
                            menu = false
                        })
                    }
                }
            }
            if (!isNew) {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    if (platform != null || task.sourceUrl.isNotBlank() || task.sourcePackageName.isNotBlank()) {
                        OutlinedButton(onClick = { SourceJumpRouter.jumpToTask(context, task, platform) }) { Text("打开来源") }
                    }
                    if (SourceJumpRouter.resolveWebHomeworkUrl(task, platform).isNotBlank()) {
                        OutlinedButton(onClick = { SourceJumpRouter.openWebHomeworkPortal(context, task, platform) }) { Text("打开网页") }
                    }
                    OutlinedButton(onClick = { CalendarSyncHelper.syncTaskToSystemCalendar(context, task) }) { Text("同步日历") }
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(context, UrgentReminderActivity::class.java)
                            .putExtra(NotificationHelper.EXTRA_TASK_ID, task.id))
                    }) { Text("预览强提醒") }
                }
            }
            ExpandableSection("更多信息", "${task.taskType.label} · 提交要求、群名和链接", Icons.AutoMirrored.Rounded.Notes) {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    TaskType.entries.forEach { type ->
                        FilterChip(task.taskType == type, { model.edit(task.copy(taskType = type)) }, { Text(type.label) })
                    }
                }
                OutlinedTextField(task.locationOrPlatform, { model.edit(task.copy(locationOrPlatform = it)) },
                    Modifier.fillMaxWidth(), label = { Text("提交地点") })
                OutlinedTextField(task.submissionRequirement, { model.edit(task.copy(submissionRequirement = it)) },
                    Modifier.fillMaxWidth(), label = { Text("提交要求") }, minLines = 2)
                OutlinedTextField(task.sourceChatName, { model.edit(task.copy(sourceChatName = it)) },
                    Modifier.fillMaxWidth(), label = { Text("课程群名或联系人") }, singleLine = true)
                OutlinedTextField(task.sourceUrl, { model.edit(task.copy(sourceUrl = it)) },
                    Modifier.fillMaxWidth(), label = { Text("作业链接或小程序短链") }, singleLine = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    HomeworkPortalPresets.QUICK_URL_PRESETS.forEach { preset ->
                        AssistChip({ model.edit(task.copy(sourceUrl = preset.webHomeworkUrl)) }, { Text(preset.label) })
                    }
                }
            }
            if (!isNew) {
                val alarms by model.alarms.collectAsStateWithLifecycle(emptyList())
                if (alarms.isNotEmpty() || task.rawMessage.isNotBlank()) {
                    ExpandableSection("提醒与原文", "已安排的提醒和原始通知", Icons.Rounded.Notifications) {
                        alarms.forEach {
                            Text(CountdownFormatter.formatDeadlineShort(it.triggerAtMillis) + when {
                                it.isFired -> " · 已触发"
                                it.isStrongAlarm -> " · 强提醒"
                                else -> " · 通知"
                            })
                        }
                        if (task.rawMessage.isNotBlank()) Text(task.rawMessage)
                    }
                }
                OutlinedButton(onClick = { model.save(toggle = true) }, modifier = Modifier.fillMaxWidth(),
                    enabled = !model.busy && task.title.isNotBlank()) {
                    Text(if (task.status == TaskStatus.COMPLETED) "恢复待办" else "标记完成")
                }
            }
        }
    }
    if (delete) ConfirmAction("删除任务？", "删除后将取消提醒，无法撤销。", "删除", { delete = false }, model::delete)
    if (discard) ConfirmAction("放弃修改？", "尚未保存的内容将丢失。", "放弃", { discard = false }, back)
}
