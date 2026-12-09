package com.ddlradar.app.ui.inbox

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.RawNotificationLogEntity
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.parser.ExtractionOutcome
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.ui.common.CountdownFormatter
import kotlinx.coroutines.launch

private enum class LogFilter(val label: String) {
    ALL("全部"),
    SAVED("已入库"),
    REJECTED("被拦截"),
    DUPLICATE("重复")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    container: AppContainer,
    onOpenTask: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allTasks by container.taskRepository.observeAllTasks().collectAsState(initial = emptyList())
    val recentLogs by container.taskRepository.observeRecentLogs().collectAsState(initial = emptyList())

    val reviewTasks = remember(allTasks) {
        allTasks.filter { it.status == TaskStatus.NEEDS_REVIEW }.sortedBy { it.deadlineEpochMillis }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedLogFilter by remember { mutableStateOf(LogFilter.ALL) }
    var showClearLogsDialog by remember { mutableStateOf(false) }

    val filteredLogs = remember(recentLogs, selectedLogFilter) {
        when (selectedLogFilter) {
            LogFilter.ALL -> recentLogs
            LogFilter.SAVED -> recentLogs.filter { it.decision == LogDecision.CREATED || it.decision == LogDecision.UPDATED }
            LogFilter.REJECTED -> recentLogs.filter {
                it.decision == LogDecision.REJECTED_NOISE || it.decision == LogDecision.AI_REJECTED || it.decision == LogDecision.AI_ERROR
            }
            LogFilter.DUPLICATE -> recentLogs.filter { it.decision == LogDecision.DUPLICATE }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Column {
                        Text("捕获收件箱", fontWeight = FontWeight.Bold)
                        Text(
                            text = "待人工核对 DDL 与系统通知捕获留痕",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (selectedTab == 1 && recentLogs.isNotEmpty()) {
                        IconButton(onClick = { showClearLogsDialog = true }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "清空日志")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("待确认 DDL (${reviewTasks.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("通知捕获日志 (${recentLogs.size})") }
                )
            }

            if (selectedTab == 0) {
                if (reviewTasks.isEmpty()) {
                    EmptyInboxMessage("暂无需要人工核对的 DDL，系统已识别的高置信度任务会直接进入主看板。")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (reviewTasks.size >= 2) {
                            item(key = "batch_confirm_bar") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "共 ${reviewTasks.size} 条待核对任务",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    reviewTasks.forEach { container.taskRepository.confirmReviewTask(it.id) }
                                                    Toast.makeText(context, "已全部确认入库", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("全部确认")
                                        }
                                    }
                                }
                            }
                        }
                        items(reviewTasks, key = { it.id }) { task ->
                            ReviewTaskCard(
                                task = task,
                                onConfirm = { scope.launch { container.taskRepository.confirmReviewTask(task.id) } },
                                onEdit = { onOpenTask(task.id) },
                                onDismiss = { scope.launch { container.taskRepository.dismissTask(task.id) } }
                            )
                        }
                    }
                }
            } else {
                if (recentLogs.isEmpty()) {
                    EmptyInboxMessage("暂无监听日志。开启系统「通知使用权」后，来自学习通、雨课堂、微信/QQ 等已启用平台的通知会在这里留痕，方便防漏复检。")
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LogFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedLogFilter == filter,
                                onClick = { selectedLogFilter = filter },
                                label = { Text(filter.label) }
                            )
                        }
                    }

                    if (filteredLogs.isEmpty()) {
                        EmptyInboxMessage("当前筛选分类下暂无通知记录。")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredLogs, key = { it.id }) { log ->
                                NotificationLogCard(
                                    log = log,
                                    onOpenLinkedTask = { id -> onOpenTask(id) },
                                    onCreateTask = {
                                        scope.launch {
                                            val outcome = container.extractionPipeline.extract(
                                                message = IncomingMessage(
                                                    packageName = log.packageName,
                                                    appLabel = log.appLabel,
                                                    title = log.title,
                                                    content = log.content,
                                                    postedAtMillis = log.postedAtMillis,
                                                    notificationKey = log.notificationKey,
                                                    isManualInput = true
                                                ),
                                                platforms = container.platformRepository.getAll(),
                                                settings = container.settingsRepository.getSettingsSnapshot()
                                            )
                                            when (outcome) {
                                                is ExtractionOutcome.Success -> {
                                                    val saved = outcome.candidates.map { candidate ->
                                                        container.taskRepository.upsertCapturedTask(candidate.task, candidate.isExtensionUpdate)
                                                    }
                                                    val (taskId, decision) = saved.first()
                                                    container.taskRepository.updateRawLogDecision(
                                                        log.id, decision, "本地识别 ${saved.size} 条任务", taskId
                                                    )
                                                    onOpenTask(taskId)
                                                }
                                                is ExtractionOutcome.RejectedByNoise -> Toast.makeText(context, outcome.reason, Toast.LENGTH_SHORT).show()
                                                is ExtractionOutcome.Failed -> Toast.makeText(context, outcome.reason, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearLogsDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogsDialog = false },
            title = { Text("清空全部通知日志？", fontWeight = FontWeight.Bold) },
            text = { Text("仅清理监听留痕日志，不会影响看板中已保存的 DDL 任务。") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearLogsDialog = false
                        scope.launch {
                            container.taskRepository.clearRawLogs()
                            Toast.makeText(context, "已清空通知捕获日志", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearLogsDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun ReviewTaskCard(
    task: DdlTaskEntity,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val deadlineTint = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${task.courseName} · ${task.sourcePlatformName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(task.title, style = MaterialTheme.typography.titleMedium)
            Text(
                "推测截止：${CountdownFormatter.formatDeadlineFull(task.deadlineEpochMillis)}",
                style = MaterialTheme.typography.bodySmall,
                color = deadlineTint
            )
            if (task.rawMessage.isNotBlank()) {
                Text(
                    text = "原文：${task.rawMessage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConfirm) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("确认无误")
                }
                OutlinedButton(onClick = onEdit) {
                    Text("修改时间")
                }
                OutlinedButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun NotificationLogCard(
    log: RawNotificationLogEntity,
    onOpenLinkedTask: (Long) -> Unit,
    onCreateTask: () -> Unit
) {
    val badgeColor = when (log.decision) {
        LogDecision.CREATED, LogDecision.UPDATED -> Color(0xFF059669)
        LogDecision.DUPLICATE -> Color(0xFF2563EB)
        LogDecision.REJECTED_NOISE, LogDecision.AI_REJECTED -> Color(0xFF64748B)
        LogDecision.AI_ERROR -> Color(0xFF64748B)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${log.appLabel} · ${CountdownFormatter.formatLogTime(log.postedAtMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = when (log.decision) {
                            LogDecision.AI_REJECTED, LogDecision.AI_ERROR -> "待核对"
                            else -> log.decision.label
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (log.title.isNotBlank()) {
                Text(log.title, style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = log.content,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            if (log.rejectReason.isNotBlank()) {
                Text(
                    text = "判定说明：${log.rejectReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (log.linkedTaskId != null) {
                    AssistChip(
                        onClick = { onOpenLinkedTask(log.linkedTaskId) },
                        label = { Text("查看任务") }
                    )
                } else {
                    AssistChip(onClick = onCreateTask, label = { Text("识别并转为任务") })
                }
            }
        }
    }
}

@Composable
private fun EmptyInboxMessage(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Inbox,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.size(14.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
