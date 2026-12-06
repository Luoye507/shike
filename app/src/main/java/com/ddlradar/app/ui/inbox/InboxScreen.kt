package com.ddlradar.app.ui.inbox

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
    var reparsingLogId by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("捕获收件箱", fontWeight = FontWeight.Bold) },
                actions = {
                    if (selectedTab == 1 && recentLogs.isNotEmpty()) {
                        IconButton(onClick = { scope.launch { container.taskRepository.clearRawLogs() } }) {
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
            TabRow(selectedTabIndex = selectedTab) {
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
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(recentLogs, key = { it.id }) { log ->
                            NotificationLogCard(
                                log = log,
                                isReparsing = reparsingLogId == log.id,
                                onOpenLinkedTask = { id -> onOpenTask(id) },
                                onRecheckWithAi = {
                                    scope.launch {
                                        reparsingLogId = log.id
                                        val platforms = container.platformRepository.getAll()
                                        val settings = container.settingsRepository.getSettingsSnapshot()
                                        val msg = IncomingMessage(
                                            packageName = log.packageName,
                                            appLabel = log.appLabel,
                                            title = log.title,
                                            content = log.content,
                                            postedAtMillis = log.postedAtMillis,
                                            notificationKey = log.notificationKey,
                                            isManualInput = true
                                        )
                                        val outcome = container.extractionPipeline.extract(
                                            message = msg,
                                            platforms = platforms,
                                            settings = settings,
                                            forceAi = settings.aiConfig.isConfigured
                                        )
                                        when (outcome) {
                                            is ExtractionOutcome.Success -> {
                                                var firstId: Long? = null
                                                var lastDecision = LogDecision.CREATED
                                                outcome.candidates.forEach { cand ->
                                                    val (taskId, decision) = container.taskRepository.upsertCapturedTask(
                                                        cand.task,
                                                        cand.isExtensionUpdate
                                                    )
                                                    if (firstId == null) firstId = taskId
                                                    lastDecision = decision
                                                }
                                                val note = if (outcome.candidates.size > 1) {
                                                    "手动复检批量入库 ${outcome.candidates.size} 条 DDL"
                                                } else {
                                                    "手动复检入库：${outcome.candidate.summaryNote}"
                                                }
                                                container.taskRepository.updateRawLogDecision(
                                                    log.id,
                                                    lastDecision,
                                                    note,
                                                    firstId
                                                )
                                                Toast.makeText(
                                                    context,
                                                    if (outcome.candidates.size > 1) "已批量解析并加入 ${outcome.candidates.size} 条 DDL" else "已解析并加入看板",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            is ExtractionOutcome.RejectedByAi -> {
                                                Toast.makeText(context, "AI 判定非 DDL：${outcome.reason}", Toast.LENGTH_SHORT).show()
                                            }
                                            is ExtractionOutcome.RejectedByNoise -> {
                                                Toast.makeText(context, outcome.reason, Toast.LENGTH_SHORT).show()
                                            }
                                            is ExtractionOutcome.Failed -> {
                                                Toast.makeText(context, outcome.reason, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                        reparsingLogId = null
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

@Composable
private fun ReviewTaskCard(
    task: DdlTaskEntity,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(16.dp)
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
                Text(
                    task.parseSource.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(task.title, style = MaterialTheme.typography.titleMedium)
            Text(
                "推测截止：${CountdownFormatter.formatDeadlineFull(task.deadlineEpochMillis)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB45309)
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
    isReparsing: Boolean,
    onOpenLinkedTask: (Long) -> Unit,
    onRecheckWithAi: () -> Unit
) {
    val badgeColor = when (log.decision) {
        LogDecision.CREATED, LogDecision.UPDATED -> Color(0xFF059669)
        LogDecision.DUPLICATE -> Color(0xFF2563EB)
        LogDecision.REJECTED_NOISE, LogDecision.AI_REJECTED -> Color(0xFF64748B)
        LogDecision.AI_ERROR -> Color(0xFFDC2626)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                        text = log.decision.label,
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
                        label = { Text("查看已生成 DDL") }
                    )
                } else {
                    AssistChip(
                        onClick = { if (!isReparsing) onRecheckWithAi() },
                        label = { Text(if (isReparsing) "解析中…" else "送 AI / 规则补解析") },
                        leadingIcon = {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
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
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
