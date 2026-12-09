package com.ddlradar.app.ui.dashboard

import android.app.DatePickerDialog
import android.app.TimePickerDialog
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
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
import com.ddlradar.app.service.SourceJumpRouter
import com.ddlradar.app.ui.common.CountdownFormatter
import com.ddlradar.app.ui.common.NotificationOnboardingDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar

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
    var showAddDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }
    var dismissedGuideInSession by remember { mutableStateOf(false) }
    var boundaryNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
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
            delay(60_000L)
            boundaryNowMillis = System.currentTimeMillis()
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

    val activeTasks = remember(allTasks) {
        allTasks.filter { it.status == TaskStatus.PENDING || it.status == TaskStatus.NEEDS_REVIEW }
            .sortedBy { it.deadlineEpochMillis }
    }
    val summary = remember(allTasks, boundaryNowMillis) { summarizeTasks(allTasks, boundaryNowMillis) }
    val urgent24hCount = summary.urgent24hCount
    val completedCount = summary.completedCount

    val displayedTasks = remember(allTasks, selectedFilter, selectedPlatformId, searchQuery, boundaryNowMillis) {
        filterAndSortTasks(allTasks, selectedFilter, selectedPlatformId, searchQuery, boundaryNowMillis)
    }

    val groupedByCourse = remember(displayedTasks, groupByCourse) {
        if (!groupByCourse) emptyList()
        else groupTasksByCourse(displayedTasks)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("拾刻", fontWeight = FontWeight.Bold)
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
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "快速添加任务")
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("待办 ${summary.activeCount} 项", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (urgent24hCount > 0) Text("紧急 $urgent24hCount", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                }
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
                                    text = "最近：${CountdownFormatter.formatRemainingShort(earliest, boundaryNowMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CountdownFormatter.urgencyLevel(earliest, boundaryNowMillis).color
                                )
                            }
                        }
                    }
                    items(courseTasks, key = { it.id }) { task ->
                        DdlTaskCard(
                            task = task,
                            platform = platformMap[task.platformId],
                            onCardClick = { onOpenTask(task.id) },
                            onJump = {
                                val res = SourceJumpRouter.jumpToTask(context, task, platformMap[task.platformId])
                                if (!res.success) onOpenTask(task.id)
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
                        onCardClick = { onOpenTask(task.id) },
                        onJump = {
                            val res = SourceJumpRouter.jumpToTask(context, task, platformMap[task.platformId])
                            if (!res.success) onOpenTask(task.id)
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
private fun DdlTaskCard(
    task: DdlTaskEntity,
    platform: PlatformConfigEntity?,
    onCardClick: () -> Unit,
    onJump: () -> Unit,
    onToggleDone: () -> Unit
) {
    val isCompleted = task.status == TaskStatus.COMPLETED
    val urgency = CountdownFormatter.urgencyLevel(task.deadlineEpochMillis, System.currentTimeMillis())
    val accentColor = if (isCompleted) Color(0xFF94A3B8) else urgency.color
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

                    if (isCompleted) {
                        Text("已完成", style = MaterialTheme.typography.labelLarge, color = accentColor, fontWeight = FontWeight.Bold)
                    } else {
                        LiveTaskCountdownBadge(task.deadlineEpochMillis, accentColor)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.weight(1f))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                                    Icons.Rounded.CheckCircle,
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
private fun LiveTaskCountdownBadge(deadlineAt: Long, color: Color) {
    var nowMillis by remember(deadlineAt) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(deadlineAt) {
        while (true) {
            val now = System.currentTimeMillis()
            nowMillis = now
            val delayMillis = CountdownFormatter.nextRefreshDelayMillis(deadlineAt, now) ?: break
            delay(delayMillis)
        }
    }
    Text(
        text = CountdownFormatter.formatLiveCountdown(deadlineAt, nowMillis),
        style = MaterialTheme.typography.labelLarge,
        color = color,
        fontWeight = FontWeight.Bold
    )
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
                "添加任务，或开启通知捕获自动发现新的截止时间。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPasteParse) {
                    Text("快速解析消息")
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
                    Icon(Icons.Rounded.Language, contentDescription = null)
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
