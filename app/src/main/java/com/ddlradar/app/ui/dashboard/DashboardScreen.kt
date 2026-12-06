package com.ddlradar.app.ui.dashboard

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.ParseSource
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.model.TaskType
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.reminder.PermissionHelper
import com.ddlradar.app.service.CalendarSyncHelper
import com.ddlradar.app.service.SourceJumpRouter
import com.ddlradar.app.ui.common.CountdownFormatter
import com.ddlradar.app.ui.common.NotificationOnboardingDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar

private enum class DashboardTabFilter(val label: String) {
    ACTIVE("全部待办"),
    URGENT_24H("24h 高危"),
    NEEDS_REVIEW("待确认"),
    COMPLETED("已完成")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    container: AppContainer,
    onOpenTask: (Long) -> Unit,
    onNavigateToParse: () -> Unit,
    onNavigateToInbox: () -> Unit,
    onNavigateToPlatforms: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val allTasks by container.taskRepository.observeAllTasks().collectAsState(initial = emptyList())
    val platforms by container.platformRepository.observeAll().collectAsState(initial = emptyList())
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = null)

    var selectedFilter by remember { mutableStateOf(DashboardTabFilter.ACTIVE) }
    var selectedPlatformId by remember { mutableStateOf<Long?>(null) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var groupByCourse by remember { mutableStateOf(false) }
    var confirmClearCompleted by remember { mutableStateOf(false) }
    var confirmArchiveOverdue by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }
    var dismissedGuideInSession by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val listenerGranted = remember(resumeTick) {
        PermissionHelper.isNotificationListenerEnabled(context)
    }

    LaunchedEffect(settings?.hasCompletedNotificationGuide, dismissedGuideInSession) {
        val loaded = settings
        if (loaded != null && !loaded.hasCompletedNotificationGuide && !dismissedGuideInSession) {
            showGuideDialog = true
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val platformMap = remember(platforms) { platforms.associateBy { it.id } }
    val tapCardDirectJump = settings?.tapCardDirectJump ?: true
    val quickLaunchPlatforms = remember(platforms, resumeTick) {
        platforms
            .filter { it.isEnabled }
            .filter { p ->
                when (p.type) {
                    PlatformType.WEBSITE -> true
                    PlatformType.MINI_PROGRAM -> true
                    PlatformType.NATIVE_APP -> !p.isChatApp || PermissionHelper.isAppInstalled(context, p.packageName)
                }
            }
            .sortedWith(
                compareByDescending<PlatformConfigEntity> { p ->
                    p.targetUrlOrScheme.isNotBlank() ||
                        (p.type == PlatformType.NATIVE_APP && PermissionHelper.isAppInstalled(context, p.packageName))
                }.thenBy { it.isChatApp }.thenBy { it.id }
            )
            .take(10)
    }

    fun handleCardClick(task: DdlTaskEntity) {
        if (tapCardDirectJump && task.status != TaskStatus.COMPLETED) {
            val res = SourceJumpRouter.jumpToTask(context, task, platformMap[task.platformId], showToast = true)
            if (!res.success) {
                onOpenTask(task.id)
            }
        } else {
            onOpenTask(task.id)
        }
    }

    val activeTasks = remember(allTasks) {
        allTasks.filter { it.status == TaskStatus.PENDING || it.status == TaskStatus.NEEDS_REVIEW }
            .sortedBy { it.deadlineEpochMillis }
    }
    val urgent24hCount = remember(activeTasks, nowMillis) {
        activeTasks.count { it.deadlineEpochMillis - nowMillis <= 24 * 3_600_000L }
    }
    val reviewCount = remember(allTasks) {
        allTasks.count { it.status == TaskStatus.NEEDS_REVIEW }
    }
    val completedCount = remember(allTasks) {
        allTasks.count { it.status == TaskStatus.COMPLETED }
    }
    val overdueCount = remember(activeTasks, nowMillis) {
        activeTasks.count { it.deadlineEpochMillis < nowMillis }
    }
    val heroTask = activeTasks.firstOrNull()

    val displayedTasks = remember(allTasks, selectedFilter, selectedPlatformId, searchQuery, nowMillis) {
        val base = when (selectedFilter) {
            DashboardTabFilter.ACTIVE -> allTasks.filter {
                it.status == TaskStatus.PENDING || it.status == TaskStatus.NEEDS_REVIEW
            }.sortedBy { it.deadlineEpochMillis }
            DashboardTabFilter.URGENT_24H -> allTasks.filter {
                (it.status == TaskStatus.PENDING || it.status == TaskStatus.NEEDS_REVIEW) &&
                    it.deadlineEpochMillis - nowMillis <= 24 * 3_600_000L
            }.sortedBy { it.deadlineEpochMillis }
            DashboardTabFilter.NEEDS_REVIEW -> allTasks.filter {
                it.status == TaskStatus.NEEDS_REVIEW
            }.sortedBy { it.deadlineEpochMillis }
            DashboardTabFilter.COMPLETED -> allTasks.filter {
                it.status == TaskStatus.COMPLETED
            }.sortedByDescending { it.updatedAt }
        }
        val byPlatform = if (selectedPlatformId == null) base
        else base.filter { it.platformId == selectedPlatformId }

        val q = searchQuery.trim()
        if (q.isEmpty()) byPlatform
        else byPlatform.filter { task ->
            task.courseName.contains(q, ignoreCase = true) ||
                task.title.contains(q, ignoreCase = true) ||
                task.sourcePlatformName.contains(q, ignoreCase = true) ||
                task.locationOrPlatform.contains(q, ignoreCase = true) ||
                task.submissionRequirement.contains(q, ignoreCase = true)
        }
    }

    val groupedByCourse = remember(displayedTasks, groupByCourse) {
        if (!groupByCourse) emptyList()
        else displayedTasks
            .groupBy { it.courseName.ifBlank { "未分类课程" } }
            .entries
            .sortedBy { (_, list) -> list.minOfOrNull { it.deadlineEpochMillis } ?: Long.MAX_VALUE }
            .map { it.key to it.value }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("拾刻", fontWeight = FontWeight.Bold)
                        Text(
                            text = "拾起每个重要截止时刻 · 全平台防漏看板",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (searchVisible && searchQuery.isNotEmpty()) {
                                searchQuery = ""
                            } else {
                                searchVisible = !searchVisible
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "搜索 DDL"
                        )
                    }
                    TextButton(onClick = onNavigateToPlatforms) {
                        Text("自定义平台")
                    }
                }
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = onNavigateToParse,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "AI 粘贴识别")
                }
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "手动新建 DDL")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!listenerGranted || settings?.hasCompletedNotificationGuide == false) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showGuideDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = Color(0xFFB45309)
                                )
                                Column {
                                    Text(
                                        text = if (!listenerGranted) "尚未开启自动捕获通知监听" else "请确认常用平台系统通知已打开",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFF78350F),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "打开学习通、雨课堂、微信/QQ 等平台通知后即可自动提取作业 DDL",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF92400E)
                                    )
                                }
                            }
                            TextButton(onClick = { showGuideDialog = true }) {
                                Text("去设置", color = Color(0xFFB45309), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                HeroCountdownCard(
                    heroTask = heroTask,
                    activeCount = activeTasks.size,
                    urgent24hCount = urgent24hCount,
                    reviewCount = reviewCount,
                    nowMillis = nowMillis,
                    tapDirectJump = tapCardDirectJump,
                    onJump = { task ->
                        val res = SourceJumpRouter.jumpToTask(context, task, platformMap[task.platformId])
                        if (!res.success) onOpenTask(task.id)
                    },
                    onOpenDetail = { task -> onOpenTask(task.id) },
                    onOpenReview = onNavigateToInbox
                )
            }

            if (quickLaunchPlatforms.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "快捷直达作业页（点击图标即刻跳转）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "管理",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable(onClick = onNavigateToPlatforms)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickLaunchPlatforms.forEach { platform ->
                                val icon = when (platform.type) {
                                    PlatformType.WEBSITE -> Icons.Rounded.Language
                                    PlatformType.MINI_PROGRAM -> Icons.Rounded.Widgets
                                    PlatformType.NATIVE_APP -> Icons.Rounded.PhoneAndroid
                                }
                                AssistChip(
                                    onClick = {
                                        val res = SourceJumpRouter.jumpToPlatformHomework(context, platform, showToast = true)
                                        if (!res.success) {
                                            onNavigateToPlatforms()
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    label = { Text(platform.name, style = MaterialTheme.typography.labelMedium) }
                                )
                            }
                        }
                    }
                }
            }

            if (searchVisible) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("搜索课程名、作业标题、平台或提交要求…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清除搜索")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardTabFilter.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedFilter == tab,
                            onClick = { selectedFilter = tab },
                            label = {
                                val badge = when (tab) {
                                    DashboardTabFilter.ACTIVE -> " (${activeTasks.size})"
                                    DashboardTabFilter.URGENT_24H -> if (urgent24hCount > 0) " ($urgent24hCount)" else ""
                                    DashboardTabFilter.NEEDS_REVIEW -> if (reviewCount > 0) " ($reviewCount)" else ""
                                    DashboardTabFilter.COMPLETED -> if (completedCount > 0) " ($completedCount)" else ""
                                }
                                Text("${tab.label}$badge")
                            }
                        )
                    }
                    FilterChip(
                        selected = groupByCourse,
                        onClick = { groupByCourse = !groupByCourse },
                        leadingIcon = {
                            Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("按课程分组") }
                    )
                }
            }

            if ((selectedFilter == DashboardTabFilter.COMPLETED && completedCount > 0) ||
                (selectedFilter == DashboardTabFilter.ACTIVE && overdueCount > 0)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedFilter == DashboardTabFilter.ACTIVE && overdueCount > 0) {
                            AssistChip(
                                onClick = { confirmArchiveOverdue = true },
                                leadingIcon = {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("一键归档已过期 ($overdueCount)") }
                            )
                        }
                        if (selectedFilter == DashboardTabFilter.COMPLETED && completedCount > 0) {
                            AssistChip(
                                onClick = { confirmClearCompleted = true },
                                leadingIcon = {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("一键清空已完成 ($completedCount)") }
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedPlatformId == null,
                        onClick = { selectedPlatformId = null },
                        label = { Text("全部平台") }
                    )
                    platforms.filter { it.isEnabled }.forEach { platform ->
                        FilterChip(
                            selected = selectedPlatformId == platform.id,
                            onClick = {
                                selectedPlatformId = if (selectedPlatformId == platform.id) null else platform.id
                            },
                            label = {
                                Text(
                                    when (platform.type) {
                                        PlatformType.WEBSITE -> "${platform.name}·网页"
                                        PlatformType.MINI_PROGRAM -> "${platform.name}·小程序"
                                        PlatformType.NATIVE_APP -> platform.name
                                    }
                                )
                            }
                        )
                    }
                }
            }

            if (displayedTasks.isEmpty()) {
                item {
                    EmptyDashboardPlaceholder(
                        onPasteParse = onNavigateToParse,
                        onManualAdd = { showAddDialog = true }
                    )
                }
            } else if (groupByCourse) {
                groupedByCourse.forEach { (courseName, courseTasks) ->
                    item(key = "course_header_$courseName") {
                        val earliest = courseTasks.minOfOrNull { it.deadlineEpochMillis }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "$courseName（${courseTasks.size}）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (earliest != null && selectedFilter != DashboardTabFilter.COMPLETED) {
                                Text(
                                    text = "最近：${CountdownFormatter.formatRemainingShort(earliest, nowMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CountdownFormatter.urgencyLevel(earliest, nowMillis).color
                                )
                            }
                        }
                    }
                    items(courseTasks, key = { it.id }) { task ->
                        DdlTaskCard(
                            task = task,
                            platform = platformMap[task.platformId],
                            nowMillis = nowMillis,
                            tapDirectJump = tapCardDirectJump,
                            onCardClick = { handleCardClick(task) },
                            onEditDetail = { onOpenTask(task.id) },
                            onJump = {
                                val res = SourceJumpRouter.jumpToTask(context, task, platformMap[task.platformId])
                                if (!res.success) onOpenTask(task.id)
                            },
                            onSyncCalendar = {
                                CalendarSyncHelper.syncTaskToSystemCalendar(context, task)
                            },
                            onToggleDone = {
                                scope.launch {
                                    if (task.status == TaskStatus.COMPLETED) {
                                        container.taskRepository.reopenTask(task.id)
                                    } else {
                                        container.taskRepository.markCompleted(task.id)
                                    }
                                }
                            }
                        )
                    }
                }
            } else {
                items(displayedTasks, key = { it.id }) { task ->
                    DdlTaskCard(
                        task = task,
                        platform = platformMap[task.platformId],
                        nowMillis = nowMillis,
                        tapDirectJump = tapCardDirectJump,
                        onCardClick = { handleCardClick(task) },
                        onEditDetail = { onOpenTask(task.id) },
                        onJump = {
                            val res = SourceJumpRouter.jumpToTask(context, task, platformMap[task.platformId])
                            if (!res.success) onOpenTask(task.id)
                        },
                        onSyncCalendar = {
                            CalendarSyncHelper.syncTaskToSystemCalendar(context, task)
                        },
                        onToggleDone = {
                            scope.launch {
                                if (task.status == TaskStatus.COMPLETED) {
                                    container.taskRepository.reopenTask(task.id)
                                } else {
                                    container.taskRepository.markCompleted(task.id)
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        QuickAddTaskDialog(
            platforms = platforms.filter { it.isEnabled },
            onDismiss = { showAddDialog = false },
            onSave = { newTask ->
                scope.launch {
                    container.taskRepository.saveTask(newTask)
                    showAddDialog = false
                }
            }
        )
    }

    if (confirmClearCompleted) {
        AlertDialog(
            onDismissRequest = { confirmClearCompleted = false },
            title = { Text("清空已完成任务？") },
            text = { Text("将永久删除当前 $completedCount 条已完成的 DDL 记录，待办任务不受影响。") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearCompleted = false
                        scope.launch {
                            val removed = container.taskRepository.clearCompletedTasks()
                            Toast.makeText(context, "已清理 $removed 条已完成任务", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCompleted = false }) { Text("取消") }
            }
        )
    }

    if (confirmArchiveOverdue) {
        AlertDialog(
            onDismissRequest = { confirmArchiveOverdue = false },
            title = { Text("一键归档已过期任务？") },
            text = { Text("将把 $overdueCount 条已超过截止时间的待办标记为「已完成」并取消其残余提醒，仍可在已完成列表恢复。") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmArchiveOverdue = false
                        scope.launch {
                            val archived = container.taskRepository.completeOverdueTasks()
                            Toast.makeText(context, "已归档 $archived 条已过期 DDL", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) { Text("确认归档") }
            },
            dismissButton = {
                TextButton(onClick = { confirmArchiveOverdue = false }) { Text("取消") }
            }
        )
    }

    if (showGuideDialog) {
        NotificationOnboardingDialog(
            platforms = platforms,
            onOpenPlatformManager = {
                showGuideDialog = false
                dismissedGuideInSession = true
                onNavigateToPlatforms()
            },
            onDismissLater = {
                showGuideDialog = false
                dismissedGuideInSession = true
            },
            onConfirmDone = {
                showGuideDialog = false
                dismissedGuideInSession = true
                scope.launch {
                    container.settingsRepository.setNotificationGuideCompleted(true)
                }
            }
        )
    }
}

@Composable
private fun HeroCountdownCard(
    heroTask: DdlTaskEntity?,
    activeCount: Int,
    urgent24hCount: Int,
    reviewCount: Int,
    nowMillis: Long,
    tapDirectJump: Boolean,
    onJump: (DdlTaskEntity) -> Unit,
    onOpenDetail: (DdlTaskEntity) -> Unit,
    onOpenReview: () -> Unit
) {
    val urgency = heroTask?.let { CountdownFormatter.urgencyLevel(it.deadlineEpochMillis, nowMillis) }
    val gradientColors = when {
        heroTask == null -> listOf(Color(0xFF1E3A8A), Color(0xFF2563EB))
        urgency?.name in listOf("OVERDUE", "CRITICAL") -> listOf(Color(0xFF991B1B), Color(0xFFDC2626))
        urgency?.name == "WARNING" -> listOf(Color(0xFFB45309), Color(0xFFD97706))
        else -> listOf(Color(0xFF1E40AF), Color(0xFF2563EB))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = heroTask != null) {
                heroTask?.let { if (tapDirectJump) onJump(it) else onOpenDetail(it) }
            },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (heroTask != null) "最近截止倒计时" else "当前全部清空",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFFE2E8F0)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroStatPill("待办 $activeCount")
                        if (urgent24hCount > 0) HeroStatPill("24h高危 $urgent24hCount", highlight = true)
                    }
                }

                if (heroTask != null) {
                    Text(
                        text = CountdownFormatter.formatDetailedCountdown(heroTask.deadlineEpochMillis, nowMillis),
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color(0xFFFEF08A),
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "【${heroTask.courseName}】${heroTask.title}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${heroTask.sourcePlatformName}（${heroTask.sourcePlatformType.label}）· ${CountdownFormatter.formatDeadlineFull(heroTask.deadlineEpochMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFE2E8F0)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onJump(heroTask) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF0F172A)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("去写作业", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onOpenDetail(heroTask) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("详情")
                        }
                        if (reviewCount > 0) {
                            OutlinedButton(
                                onClick = onOpenReview,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("待确认 $reviewCount 条")
                            }
                        }
                    }
                } else {
                    Text(
                        text = "暂无即将截止的作业或日程",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "开启通知监听自动捕获学习通/雨课堂/微信QQ通知，或点击右下角粘贴群消息用 AI 提取。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFDBEAFE)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(text: String, highlight: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (highlight) Color(0x33FEF08A) else Color(0x26FFFFFF)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) Color(0xFFFEF08A) else Color.White
        )
    }
}

@Composable
private fun DdlTaskCard(
    task: DdlTaskEntity,
    platform: PlatformConfigEntity?,
    nowMillis: Long,
    tapDirectJump: Boolean,
    onCardClick: () -> Unit,
    onEditDetail: () -> Unit,
    onJump: () -> Unit,
    onSyncCalendar: () -> Unit,
    onToggleDone: () -> Unit
) {
    val isCompleted = task.status == TaskStatus.COMPLETED
    val urgency = CountdownFormatter.urgencyLevel(task.deadlineEpochMillis, nowMillis)
    val accentColor = if (isCompleted) Color(0xFF94A3B8) else urgency.color
    val jumpTag = SourceJumpRouter.shortJumpLabel(task, platform)
    val platformIcon = when (platform?.type ?: task.sourcePlatformType) {
        PlatformType.WEBSITE -> Icons.Rounded.Language
        PlatformType.MINI_PROGRAM -> Icons.Rounded.Widgets
        PlatformType.NATIVE_APP -> Icons.Rounded.PhoneAndroid
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = task.courseName,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = task.taskType.label,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (task.status == TaskStatus.NEEDS_REVIEW) {
                            Surface(
                                color = Color(0xFFFEF3C7),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "待核对",
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB45309)
                                )
                            }
                        }
                    }

                    Text(
                        text = if (isCompleted) "已完成" else CountdownFormatter.formatRemainingShort(task.deadlineEpochMillis, nowMillis),
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = CountdownFormatter.formatDeadlineShort(task.deadlineEpochMillis),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = platformIcon,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${task.sourcePlatformName} · ${task.sourcePlatformType.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (task.submissionRequirement.isNotBlank() || task.locationOrPlatform.isNotBlank()) {
                    val info = listOf(task.locationOrPlatform, task.submissionRequirement)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (task.strongReminderEnabled && !isCompleted) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = Color(0xFFEA580C)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = if (tapDirectJump) "点卡片$jumpTag" else "临期强提醒",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFEA580C),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (!isCompleted && tapDirectJump) {
                            Text(
                                text = "点卡片$jumpTag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onEditDetail,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = "编辑详情",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        if (!isCompleted) {
                            IconButton(
                                onClick = onSyncCalendar,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CalendarMonth,
                                    contentDescription = "同步到系统日历",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        AssistChip(
                            onClick = onJump,
                            label = { Text("去作业页", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                        AssistChip(
                            onClick = onToggleDone,
                            label = {
                                Text(
                                    if (isCompleted) "恢复" else "完成",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (isCompleted) Icons.Rounded.Replay else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDashboardPlaceholder(
    onPasteParse: () -> Unit,
    onManualAdd: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text("当前筛选下暂无 DDL", style = MaterialTheme.typography.titleMedium)
            Text(
                "可以复制微信/QQ 课程群通知用 AI 一键解析，或手动添加学习通、网页与小程序任务。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPasteParse) {
                    Text("AI 粘贴识别")
                }
                OutlinedButton(onClick = onManualAdd) {
                    Text("手动新建")
                }
            }
        }
    }
}

@Composable
private fun QuickAddTaskDialog(
    platforms: List<PlatformConfigEntity>,
    onDismiss: () -> Unit,
    onSave: (DdlTaskEntity) -> Unit
) {
    val context = LocalContext.current
    var courseName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var taskType by remember { mutableStateOf(TaskType.HOMEWORK) }
    var selectedPlatform by remember { mutableStateOf(platforms.firstOrNull()) }
    var location by remember { mutableStateOf("") }
    var requirement by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var strongReminder by remember { mutableStateOf(true) }

    var deadlineMillis by remember {
        mutableLongStateOf(
            ZonedDateTime.now(ZoneId.systemDefault())
                .plusDays(1)
                .withHour(23)
                .withMinute(59)
                .withSecond(0)
                .toInstant()
                .toEpochMilli()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建 DDL 任务") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = courseName,
                    onValueChange = { courseName = it },
                    label = { Text("课程名（如 数据结构）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("任务标题（如 第4次作业 / 实验报告）") },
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

                Text("所属平台（App / 网页 / 小程序）", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    platforms.forEach { p ->
                        FilterChip(
                            selected = selectedPlatform?.id == p.id,
                            onClick = {
                                selectedPlatform = p
                                if (customUrl.isBlank() && p.targetUrlOrScheme.isNotBlank()) {
                                    customUrl = p.targetUrlOrScheme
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
                                        val picked = Calendar.getInstance().apply {
                                            set(y, m, d, h, min, 0)
                                        }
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
                    Text("截止：${CountdownFormatter.formatDeadlineFull(deadlineMillis)}")
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("提交平台/教室地点（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = requirement,
                    onValueChange = { requirement = it },
                    label = { Text("提交要求（选填，如 PDF 学号命名）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("直达网址/小程序短链（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("开启临期强提醒", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = strongReminder, onCheckedChange = { strongReminder = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val p = selectedPlatform
                    onSave(
                        DdlTaskEntity(
                            platformId = p?.id,
                            courseName = courseName.ifBlank { "未分类课程" },
                            title = title.trim(),
                            taskType = taskType,
                            deadlineEpochMillis = deadlineMillis,
                            isDeadlineConfirmed = true,
                            locationOrPlatform = location.trim().ifBlank { p?.name.orEmpty() },
                            submissionRequirement = requirement.trim(),
                            sourcePlatformName = p?.name ?: "手动录入",
                            sourcePlatformType = p?.type ?: PlatformType.NATIVE_APP,
                            sourcePackageName = p?.effectiveHostPackage().orEmpty(),
                            sourceMiniProgramHost = p?.hostApp ?: MiniProgramHost.NONE,
                            sourceUrl = customUrl.trim().ifBlank { p?.targetUrlOrScheme.orEmpty() },
                            parseSource = ParseSource.MANUAL,
                            status = TaskStatus.PENDING,
                            strongReminderEnabled = strongReminder
                        )
                    )
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
