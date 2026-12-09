package com.ddlradar.app.ui.dashboard

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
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
import com.ddlradar.app.ui.common.UrgencyLevel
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
    var platformMenuExpanded by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var groupByCourse by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showArchiveOverdueDialog by remember { mutableStateOf(false) }
    var showClearCompletedDialog by remember { mutableStateOf(false) }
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
    val heroTask = activeTasks.firstOrNull()
    val enabledPlatforms = remember(platforms) { platforms.filter { it.isEnabled } }
    val selectedPlatform = selectedPlatformId?.let { platformMap[it] }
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Column {
                        Text(
                            text = "拾刻",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "全平台 DDL 防漏看板",
                            style = MaterialTheme.typography.labelSmall,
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
                    Surface(
                        onClick = onNavigateToPlatforms,
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "平台",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hero_overview") {
                DashboardHeroCard(
                    summary = summary,
                    heroTask = heroTask,
                    selectedFilter = selectedFilter,
                    onSelectFilter = { selectedFilter = it },
                    onJumpHero = { task ->
                        val res = SourceJumpRouter.jumpToTask(context, task, platformMap[task.platformId])
                        if (!res.success) onOpenTask(task.id)
                    },
                    onOpenHero = { task -> onOpenTask(task.id) }
                )
            }

            if (!listenerGranted || settings?.hasCompletedNotificationGuide == false) {
                item(key = "listener_banner") {
                    val isDark = isSystemInDarkTheme()
                    val bannerBg = if (isDark) Color(0xFF3F2B08) else Color(0xFFFEF3C7)
                    val bannerTitle = if (isDark) Color(0xFFFDE68A) else Color(0xFF78350F)
                    val bannerBody = if (isDark) Color(0xFFFCD34D).copy(alpha = 0.85f) else Color(0xFF92400E)
                    val bannerAccent = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showGuideDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = bannerBg)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                    tint = bannerAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = if (!listenerGranted) "尚未开启自动捕获通知监听" else "请确认常用平台系统通知已打开",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = bannerTitle,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "开启学习通、雨课堂、微信/QQ 通知即可自动提取作业 DDL",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = bannerBody
                                    )
                                }
                            }
                            TextButton(
                                onClick = { showGuideDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("去设置", color = bannerAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (quickLaunchPlatforms.isNotEmpty()) {
                item(key = "quick_launch_dock") {
                    QuickLaunchDock(
                        platforms = quickLaunchPlatforms,
                        onLaunch = { platform ->
                            val res = SourceJumpRouter.jumpToPlatformHomework(context, platform, showToast = true)
                            if (!res.success) {
                                onNavigateToPlatforms()
                            }
                        },
                        onManagePlatforms = onNavigateToPlatforms
                    )
                }
            }

            if (searchVisible) {
                item(key = "search_bar") {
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

            item(key = "unified_filter_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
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

                    if (enabledPlatforms.isNotEmpty()) {
                        Box {
                            FilterChip(
                                selected = selectedPlatform != null,
                                onClick = { platformMenuExpanded = true },
                                label = {
                                    Text(selectedPlatform?.name ?: "全部平台")
                                },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "选择平台筛选",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                            DropdownMenu(
                                expanded = platformMenuExpanded,
                                onDismissRequest = { platformMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("全部平台") },
                                    trailingIcon = if (selectedPlatformId == null) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        selectedPlatformId = null
                                        platformMenuExpanded = false
                                    }
                                )
                                enabledPlatforms.forEach { platform ->
                                    val icon = when (platform.type) {
                                        PlatformType.WEBSITE -> Icons.Rounded.Language
                                        PlatformType.MINI_PROGRAM -> Icons.Rounded.Widgets
                                        PlatformType.NATIVE_APP -> Icons.Rounded.PhoneAndroid
                                    }
                                    val suffix = when (platform.type) {
                                        PlatformType.WEBSITE -> " · 网页"
                                        PlatformType.MINI_PROGRAM -> " · 小程序"
                                        PlatformType.NATIVE_APP -> ""
                                    }
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        text = { Text("${platform.name}$suffix") },
                                        trailingIcon = if (selectedPlatformId == platform.id) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            selectedPlatformId = platform.id
                                            platformMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    FilterChip(
                        selected = groupByCourse,
                        onClick = { groupByCourse = !groupByCourse },
                        leadingIcon = {
                            Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("按课程") }
                    )
                }
            }

            if (selectedFilter == DashboardTabFilter.ACTIVE && summary.overdueCount > 0) {
                item(key = "overdue_archive_bar") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "有 ${summary.overdueCount} 项已逾期未处理",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = { showArchiveOverdueDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "一键归档为已完成",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (selectedFilter == DashboardTabFilter.COMPLETED && completedCount > 0) {
                item(key = "completed_cleanup_bar") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "已完成 $completedCount 项任务",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { showClearCompletedDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "清空已完成",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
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
                            tapCardDirectJump = tapCardDirectJump,
                            onOpenDetail = { onOpenTask(task.id) },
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
                        tapCardDirectJump = tapCardDirectJump,
                        onOpenDetail = { onOpenTask(task.id) },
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

    if (showArchiveOverdueDialog) {
        AlertDialog(
            onDismissRequest = { showArchiveOverdueDialog = false },
            title = { Text("一键归档已逾期任务？", fontWeight = FontWeight.Bold) },
            text = { Text("将当前 ${summary.overdueCount} 项已逾期的待办任务批量标记为「已完成」并取消残留提醒。") },
            confirmButton = {
                Button(
                    onClick = {
                        showArchiveOverdueDialog = false
                        scope.launch {
                            val count = container.taskRepository.completeOverdueTasks()
                            Toast.makeText(context, "已归档 $count 项逾期任务", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("确认归档")
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveOverdueDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showClearCompletedDialog) {
        AlertDialog(
            onDismissRequest = { showClearCompletedDialog = false },
            title = { Text("清空全部已完成任务？", fontWeight = FontWeight.Bold) },
            text = { Text("将永久删除 $completedCount 条已完成记录，无法撤销。") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCompletedDialog = false
                        scope.launch {
                            val count = container.taskRepository.clearCompletedTasks()
                            Toast.makeText(context, "已清空 $count 条已完成任务", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCompletedDialog = false }) {
                    Text("取消")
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
private fun DashboardHeroCard(
    summary: DashboardSummary,
    heroTask: DdlTaskEntity?,
    selectedFilter: DashboardTabFilter,
    onSelectFilter: (DashboardTabFilter) -> Unit,
    onJumpHero: (DdlTaskEntity) -> Unit,
    onOpenHero: (DdlTaskEntity) -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val gradientColors = if (isDark) {
        listOf(Color(0xFF1E3A8A), Color(0xFF0C4A6E))
    } else {
        listOf(Color(0xFF1D4ED8), Color(0xFF0284C7))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatPill(
                    label = "待办",
                    value = summary.activeCount.toString(),
                    selected = selectedFilter == DashboardTabFilter.ACTIVE,
                    highlightValue = false,
                    onClick = { onSelectFilter(DashboardTabFilter.ACTIVE) },
                    modifier = Modifier.weight(1f)
                )
                HeroStatPill(
                    label = "24h 紧急",
                    value = summary.urgent24hCount.toString(),
                    selected = selectedFilter == DashboardTabFilter.URGENT_24H,
                    highlightValue = summary.urgent24hCount > 0,
                    onClick = { onSelectFilter(DashboardTabFilter.URGENT_24H) },
                    modifier = Modifier.weight(1f)
                )
                HeroStatPill(
                    label = "已完成",
                    value = summary.completedCount.toString(),
                    selected = selectedFilter == DashboardTabFilter.COMPLETED,
                    highlightValue = false,
                    onClick = { onSelectFilter(DashboardTabFilter.COMPLETED) },
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

            if (heroTask != null) {
                val heroUrgency = CountdownFormatter.urgencyLevel(heroTask.deadlineEpochMillis)
                val countdownColor = if (
                    heroUrgency == UrgencyLevel.OVERDUE || heroUrgency == UrgencyLevel.CRITICAL
                ) {
                    Color(0xFFFDE68A)
                } else {
                    Color.White
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "最近截止 · ${heroTask.taskType.label}",
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                        LiveTaskCountdownBadge(
                            deadlineAt = heroTask.deadlineEpochMillis,
                            color = countdownColor,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Text(
                        text = "【${heroTask.courseName}】${heroTask.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = Color.White.copy(alpha = 0.82f)
                        )
                        Text(
                            text = "${CountdownFormatter.formatDeadlineShort(heroTask.deadlineEpochMillis)} · ${heroTask.sourcePlatformName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { onJumpHero(heroTask) },
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = Color(0xFF1D4ED8)
                                )
                                Text(
                                    text = "直达作业页",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1D4ED8)
                                )
                            }
                        }

                        Surface(
                            onClick = { onOpenHero(heroTask) },
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "查看详情",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "当前全部清空",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "暂无待办 DDL，开启监听或点右下角随时记一条",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.84f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(
    label: String,
    value: String,
    selected: Boolean,
    highlightValue: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = if (selected) 0.22f else 0.12f),
        border = if (selected) BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)) else null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (highlightValue) Color(0xFFFDE68A) else Color.White
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickLaunchDock(
    platforms: List<PlatformConfigEntity>,
    onLaunch: (PlatformConfigEntity) -> Unit,
    onManagePlatforms: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "快捷直达作业页",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onManagePlatforms)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "管理",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                platforms.forEach { platform ->
                    val icon = when (platform.type) {
                        PlatformType.WEBSITE -> Icons.Rounded.Language
                        PlatformType.MINI_PROGRAM -> Icons.Rounded.Widgets
                        PlatformType.NATIVE_APP -> Icons.Rounded.PhoneAndroid
                    }
                    Surface(
                        onClick = { onLaunch(platform) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = 0.6.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = platform.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DdlTaskCard(
    task: DdlTaskEntity,
    platform: PlatformConfigEntity?,
    tapCardDirectJump: Boolean,
    onOpenDetail: () -> Unit,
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
            .clickable {
                if (tapCardDirectJump && !isCompleted) onJump() else onOpenDetail()
            },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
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

                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (task.submissionRequirement.isNotBlank()) {
                    Text(
                        text = task.submissionRequirement,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenDetail,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "编辑详情",
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
private fun LiveTaskCountdownBadge(
    deadlineAt: Long,
    color: Color,
    style: TextStyle = MaterialTheme.typography.labelLarge
) {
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
        style = style,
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
                    Icon(Icons.Rounded.Schedule, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("截止：${CountdownFormatter.formatDeadlineFull(deadlineMillis)}")
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val endOfDay: (Long) -> Long = { plusDays ->
                        ZonedDateTime.now(ZoneId.systemDefault())
                            .plusDays(plusDays)
                            .withHour(23).withMinute(59).withSecond(0).withNano(0)
                            .toInstant().toEpochMilli()
                    }
                    AssistChip(
                        onClick = { deadlineMillis = endOfDay(0) },
                        label = { Text("今晚 23:59", style = MaterialTheme.typography.labelSmall) }
                    )
                    AssistChip(
                        onClick = { deadlineMillis = endOfDay(1) },
                        label = { Text("明晚 23:59", style = MaterialTheme.typography.labelSmall) }
                    )
                    AssistChip(
                        onClick = { deadlineMillis = endOfDay(2) },
                        label = { Text("后天 23:59", style = MaterialTheme.typography.labelSmall) }
                    )
                    AssistChip(
                        onClick = { deadlineMillis = endOfDay(7) },
                        label = { Text("下周今天", style = MaterialTheme.typography.labelSmall) }
                    )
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
