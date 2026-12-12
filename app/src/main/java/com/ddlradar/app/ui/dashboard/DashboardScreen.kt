package com.ddlradar.app.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.service.SourceJumpRouter
import com.ddlradar.app.ui.TaskState
import com.ddlradar.app.ui.TasksViewModel
import com.ddlradar.app.ui.common.*
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DashboardScreen(
    state: TaskState,
    model: TasksViewModel,
    open: (Long) -> Unit,
    add: () -> Unit,
    parse: () -> Unit,
    inbox: () -> Unit,
    platforms: () -> Unit
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(DashboardTabFilter.ACTIVE) }
    var query by rememberSaveable { mutableStateOf("") }
    var platformId by rememberSaveable { mutableStateOf<Long?>(null) }
    var grouped by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showLauncher by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf(false) }
    var offerGuide by rememberSaveable { mutableStateOf(!model.guideDismissed) }
    fun dismissGuide() {
        guide = false
        offerGuide = false
        model.guideDismissed = true
    }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(60_000 - value % 60_000)
        }
    }
    val selected = state.platformById[platformId]
    val summary = remember(state.tasks, now) { summarizeTasks(state.tasks, now) }
    val shown = remember(state.tasks, tab, selected, query, now) {
        filterAndSortTasks(state.tasks, tab, selected?.id, query, now)
    }
    val groups = remember(shown, grouped) {
        if (grouped) groupTasksByCourse(shown) else listOf("" to shown)
    }
    val focus = shown.firstOrNull { it.deadlineEpochMillis >= now && it.status == TaskStatus.PENDING }
    val completed = tab == DashboardTabFilter.COMPLETED
    val filtered = query.isNotBlank() || selected != null
    val batchLabel = if (completed) "清空已完成" else "归档逾期任务"
    val colors = MaterialTheme.colorScheme

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("拾刻", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    ActionIcon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "搜索任务") {
                        searching = !searching
                        if (!searching) query = ""
                    }
                    Box {
                        ActionIcon(Icons.Rounded.Apps, "直达平台") { showLauncher = true }
                        DropdownMenu(showLauncher, { showLauncher = false }) {
                            DropdownMenuItem(text = { Text("管理平台") }, onClick = { showLauncher = false; platforms() })
                            HorizontalDivider()
                            state.enabled.forEach { platform ->
                                DropdownMenuItem(text = { Text(platform.name) }, onClick = {
                                    showLauncher = false
                                    if (!SourceJumpRouter.jumpToPlatformHomework(context, platform, true).success) platforms()
                                })
                            }
                        }
                    }
                    Box {
                        ActionIcon(Icons.Rounded.Tune, "筛选与整理") { showMenu = true }
                        DropdownMenu(showMenu, { showMenu = false }) {
                            DropdownMenuItem(text = { Text(if (grouped) "按时间排序" else "按课程分组") },
                                onClick = { grouped = !grouped; showMenu = false })
                            if (!filtered && ((completed && summary.completedCount > 0) ||
                                    (!completed && summary.overdueCount > 0))) {
                                DropdownMenuItem(text = { Text(batchLabel, color = colors.error) },
                                    onClick = { showMenu = false; confirm = true })
                            }
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text("全部平台") }, onClick = { platformId = null; showMenu = false })
                            state.platforms.filter { platform -> state.tasks.any { it.platformId == platform.id } }.forEach { platform ->
                                DropdownMenuItem(text = { Text(platform.name) },
                                    onClick = { platformId = platform.id; showMenu = false })
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val scale by animateFloatAsState(if (pressed) .96f else 1f, tween(120), label = "add")
            ExtendedFloatingActionButton(onClick = add, containerColor = colors.primary, contentColor = colors.onPrimary,
                modifier = Modifier.scale(scale), interactionSource = interaction) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("新建任务")
            }
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item("header") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(LocalDate.now().format(DateTimeFormatter.ofPattern("M 月 d 日  EEEE", Locale.CHINA)),
                            style = MaterialTheme.typography.titleMedium)
                        if (summary.overdueCount > 0) Text("${summary.overdueCount} 项已逾期",
                            style = MaterialTheme.typography.bodySmall, color = colors.error)
                    }
                    TextButton(onClick = parse) {
                        Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("粘贴识别")
                    }
                }
                Reveal(searching) {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("搜索任务、课程、群名或平台") }, shape = RoundedCornerShape(16.dp))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    val counts = listOf(summary.activeCount, summary.urgent24hCount, summary.completedCount)
                    DashboardTabFilter.entries.forEachIndexed { index, filter ->
                        FilterChip(selected = tab == filter, onClick = { tab = filter },
                            label = { Text("${filter.label}  ${counts[index]}") }, shape = RoundedCornerShape(50))
                    }
                }
                if (selected != null || grouped) Row(Modifier.horizontalScroll(rememberScrollState())) {
                    selected?.let { InputChip(true, { platformId = null }, { Text(it.name) },
                        trailingIcon = { Icon(Icons.Rounded.Close, "清除平台筛选") }) }
                    if (grouped) InputChip(true, { grouped = false }, { Text("按课程") },
                        trailingIcon = { Icon(Icons.Rounded.Close, "取消分组") })
                }
                if (state.review.isNotEmpty() && !completed) {
                    TextButton(onClick = inbox) { Text("${state.review.size} 项截止时间待确认") }
                }
            }
            if (offerGuide && !state.settings.hasCompletedNotificationGuide && !filtered && tab == DashboardTabFilter.ACTIVE) {
                item("onboarding") {
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = colors.primaryContainer) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text("从课程通知自动添加任务", style = MaterialTheme.typography.titleMedium)
                            Text("只在本机识别，随时可以关闭", style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = { guide = true }) { Text("设置自动识别") }
                                TextButton(onClick = { dismissGuide() }) { Text("稍后再说") }
                            }
                        }
                    }
                }
            }
            if (isDashboardEmpty(shown)) {
                item("empty") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = RoundedCornerShape(24.dp), color = colors.primaryContainer) {
                            Icon(Icons.Rounded.EventAvailable, null, Modifier.padding(18.dp).size(36.dp), tint = colors.primary)
                        }
                        Text(when {
                            filtered -> "没有匹配的任务"
                            completed -> "还没有完成记录"
                            tab == DashboardTabFilter.URGENT_24H -> "暂无紧急任务"
                            else -> "暂无待办"
                        }, style = MaterialTheme.typography.titleLarge)
                        if (filtered) TextButton(onClick = { query = ""; platformId = null }) { Text("清除筛选") }
                        else if (tab == DashboardTabFilter.ACTIVE) Text("新建任务，或粘贴老师发来的通知",
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
            }
            groups.forEach { (course, tasks) ->
                if (grouped) item("course-$course") {
                    Text("$course  ·  ${tasks.size}", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp))
                }
                items(tasks, key = { it.id }) { task ->
                    val direct = state.settings.tapCardDirectJump && task.status == TaskStatus.PENDING &&
                        (task.platformId != null || task.sourceUrl.isNotBlank() ||
                            task.sourcePackageName.isNotBlank() || task.sourceNotificationKey.isNotBlank())
                    TaskRow(task, now, focus?.id == task.id, direct,
                        modifier = Modifier.animateItem(tween(150), tween(230), tween(130)),
                        toggle = { model.toggle(task) }, edit = { open(task.id) },
                        jump = {
                            if (!SourceJumpRouter.jumpToTask(context, task, state.platformById[task.platformId]).success) open(task.id)
                        })
                }
            }
        }
    }
    if (confirm) ConfirmAction(batchLabel,
        if (completed) "永久删除全部 ${summary.completedCount} 条完成记录，无法撤销。"
        else "将全部 ${summary.overdueCount} 项逾期任务标为已完成，并取消提醒。",
        batchLabel, { confirm = false }) { if (completed) model.clearCompleted() else model.archive() }
    if (guide) NotificationOnboardingDialog(
        platforms = state.platforms, onOpenPlatformManager = { dismissGuide(); platforms() },
        onDismissLater = { dismissGuide() }, onConfirmDone = { dismissGuide(); model.finishGuide() }
    )
}

@Composable
private fun TaskRow(
    task: DdlTaskEntity, now: Long, focus: Boolean, direct: Boolean, modifier: Modifier,
    toggle: () -> Unit, edit: () -> Unit, jump: () -> Unit
) {
    val done = task.status == TaskStatus.COMPLETED
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = if (focus) colors.primaryContainer else colors.surface) {
        Row(Modifier.clickable(onClick = if (direct) jump else edit).padding(vertical = 12.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(done, { toggle() })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (focus) Text("最近截止", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                Text(task.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOf(task.courseName, task.sourcePlatformName).filter(String::isNotBlank).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = colors.onSurfaceVariant)
                Text(CountdownFormatter.formatDeadlineShort(task.deadlineEpochMillis), style = MaterialTheme.typography.bodyMedium)
                when {
                    done -> Unit
                    task.status == TaskStatus.NEEDS_REVIEW -> Text("待确认", color = colors.primary)
                    focus -> LiveCountdown(task.deadlineEpochMillis)
                    else -> Text(CountdownFormatter.formatRemainingShort(task.deadlineEpochMillis, now),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (task.deadlineEpochMillis < now) colors.error else colors.primary)
                }
            }
            ActionIcon(Icons.Rounded.Edit, "编辑${task.title}", edit)
        }
    }
}
