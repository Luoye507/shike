package com.ddlradar.app.ui.inbox

import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddlradar.app.data.db.RawNotificationLogEntity
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.ui.TaskState
import com.ddlradar.app.ui.TasksViewModel
import com.ddlradar.app.ui.common.ActionIcon
import com.ddlradar.app.ui.common.ConfirmAction
import com.ddlradar.app.ui.common.CountdownFormatter

private enum class LogFilter(val label: String) {
    ALL("全部"), SAVED("已保存"), REJECTED("已拦截"), DUPLICATE("重复");

    fun matches(log: RawNotificationLogEntity) = when (this) {
        ALL -> true
        SAVED -> log.decision == LogDecision.CREATED || log.decision == LogDecision.UPDATED
        DUPLICATE -> log.decision == LogDecision.DUPLICATE
        REJECTED -> log.decision in setOf(LogDecision.REJECTED_NOISE, LogDecision.AI_REJECTED, LogDecision.AI_ERROR)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InboxScreen(
    state: TaskState, model: TasksViewModel, open: (Long) -> Unit, parse: (RawNotificationLogEntity) -> Unit
) {
    var history by rememberSaveable { mutableStateOf(state.review.isEmpty()) }
    var filter by rememberSaveable { mutableStateOf(LogFilter.ALL) }
    var confirm by remember { mutableStateOf(false) }
    val logs by model.logs.collectAsStateWithLifecycle(emptyList())
    val shown = remember(logs, filter) { logs.filter(filter::matches) }
    val linked = remember(state.tasks) { state.tasks.mapTo(mutableSetOf()) { it.id } }
    Scaffold(topBar = {
        TopAppBar(title = { Text("收件箱") }, actions = {
            if (history && logs.isNotEmpty()) ActionIcon(Icons.Rounded.DeleteOutline, "清空记录") { confirm = true }
            if (!history && state.review.size > 1) TextButton({ confirm = true }) { Text("全部确认") }
        })
    }) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(if (history) 1 else 0, containerColor = MaterialTheme.colorScheme.background) {
                Tab(!history, { history = false }, text = { Text("待确认  ${state.review.size}") })
                Tab(history, { history = true }, text = { Text("捕获记录") })
            }
            key(history, filter) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (history) {
                        item {
                            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                                LogFilter.entries.forEach {
                                    FilterChip(filter == it, { filter = it }, { Text(it.label) })
                                }
                            }
                        }
                        if (shown.isEmpty()) item { Text("暂无匹配记录") }
                        items(shown, key = { it.id }) { log ->
                            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${log.appLabel} · ${CountdownFormatter.formatLogTime(log.postedAtMillis)}",
                                        style = MaterialTheme.typography.bodySmall)
                                    if (log.title.isNotBlank()) Text(log.title, style = MaterialTheme.typography.titleMedium)
                                    Text(log.content, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                    Text("${log.decision.label}  ${log.rejectReason}", style = MaterialTheme.typography.bodySmall)
                                    val id = log.linkedTaskId
                                    if (id != null && id in linked) TextButton({ open(id) }) { Text("查看任务") }
                                    else TextButton({ parse(log) }) { Text("重新识别") }
                                }
                            }
                        }
                    } else {
                        if (state.review.isEmpty()) item { Text("没有需要确认的任务") }
                        items(state.review, key = { it.id }) { task ->
                            Surface(Modifier.fillMaxWidth().animateItem(tween(160), tween(220), tween(130)),
                                shape = RoundedCornerShape(16.dp)) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(task.title, style = MaterialTheme.typography.titleMedium)
                                    Text(task.rawMessage, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                    Text("推测截止 ${CountdownFormatter.formatDeadlineFull(task.deadlineEpochMillis)}",
                                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                                    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                                        Button({ model.confirm(listOf(task.id)) }) { Text("确认时间") }
                                        TextButton({ open(task.id) }) { Text("修改") }
                                        TextButton({ model.dismiss(task.id) }) { Text("忽略") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirm) {
        if (history) ConfirmAction("清空捕获记录？", "将删除所有记录，已保存的任务会保留。", "清空", { confirm = false }, model::clearLogs)
        else ConfirmAction("确认全部时间？", "将采用这 ${state.review.size} 项任务的推测时间。", "确认", { confirm = false }) {
            model.confirm(state.review.map { it.id })
        }
    }
}
