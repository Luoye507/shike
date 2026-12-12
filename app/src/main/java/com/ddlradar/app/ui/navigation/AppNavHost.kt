package com.ddlradar.app.ui.navigation

import android.widget.Toast
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ddlradar.app.IncomingNavigationEvent
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.RawNotificationLogEntity
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.ui.TasksViewModel
import com.ddlradar.app.ui.common.AppUpdateDialog
import com.ddlradar.app.ui.common.endOfDay
import com.ddlradar.app.ui.dashboard.DashboardScreen
import com.ddlradar.app.ui.detail.TaskDetailScreen
import com.ddlradar.app.ui.detail.TaskEditor
import com.ddlradar.app.ui.inbox.InboxScreen
import com.ddlradar.app.ui.parse.ParseEditor
import com.ddlradar.app.ui.parse.QuickParseScreen
import com.ddlradar.app.ui.parse.resolveParseShare
import com.ddlradar.app.ui.platforms.PlatformManagerScreen
import com.ddlradar.app.ui.settings.SettingsScreen
import com.ddlradar.app.update.UpdateCheckResult
import com.ddlradar.app.update.UpdateReleaseInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object Routes {
    const val DASHBOARD = "dashboard"
    const val INBOX = "inbox"
    const val PARSE = "parse"
    const val SETTINGS = "settings"
    const val PLATFORMS = "platforms"
    const val NEW = "new"
    const val DETAIL = "task_detail/{taskId}"
    fun detail(taskId: Long) = "task_detail/$taskId"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun DdlRadarApp(
    container: AppContainer,
    incomingEvent: IncomingNavigationEvent?,
    onConsumeEvent: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val context = LocalContext.current
    val model = viewModel {
        TasksViewModel(container.taskRepository, container.platformRepository, container.settingsRepository)
    }
    val state = model.state.collectAsStateWithLifecycle().value ?: return
    val reviewCount = state.review.size
    val scope = rememberCoroutineScope()
    var share by remember { mutableStateOf<IncomingNavigationEvent?>(null) }
    var sourceLog by remember { mutableStateOf<RawNotificationLogEntity?>(null) }
    LaunchedEffect(model) {
        model.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    var startupUpdateRelease by remember { mutableStateOf<UpdateReleaseInfo?>(null) }

    // Silent startup update check (runs once per session if user configured an update feed)
    LaunchedEffect(Unit) {
        delay(1500L)
        val updateConfig = container.settingsRepository.getSettingsSnapshot().updateConfig
        if (updateConfig.isConfigured && updateConfig.autoCheckOnStart) {
            val result = container.appUpdateManager.checkForUpdate(updateConfig)
            if (result is UpdateCheckResult.Available) {
                val release = result.release
                val isSkipped = !release.forceUpdate &&
                    release.versionCode > 0 &&
                    release.versionCode == updateConfig.ignoredVersionCode
                if (!isSkipped) {
                    startupUpdateRelease = release
                }
            }
        }
    }

    LaunchedEffect(incomingEvent?.eventId) {
        val event = incomingEvent ?: return@LaunchedEffect
        when {
            event.openTaskId != null -> {
                navController.navigate(Routes.detail(event.openTaskId))
            }
            !event.sharedText.isNullOrBlank() ||
                !event.sharedSubject.isNullOrBlank() ||
                !event.sharedImageUri.isNullOrBlank() -> {
                share = event
                sourceLog = null
                navController.navigate(Routes.PARSE)
            }
        }
        onConsumeEvent()
    }

    val tabs = listOf(
        BottomTab(Routes.DASHBOARD, "任务", Icons.Rounded.Dashboard),
        BottomTab(Routes.INBOX, "收件箱", Icons.Rounded.Inbox),
        BottomTab(Routes.SETTINGS, "设置", Icons.Rounded.Settings)
    )

    val back: () -> Unit = { navController.popBackStack() }
    val open: (Long) -> Unit = { navController.navigate(Routes.detail(it)) }
    val home: () -> Unit = {
        navController.navigate(Routes.DASHBOARD) {
            popUpTo(Routes.DASHBOARD) { inclusive = true }
        }
    }
    val parse: (RawNotificationLogEntity?) -> Unit = {
        share = null
        sourceLog = it
        navController.navigate(Routes.PARSE)
    }

    val showBottomBar = currentRoute in tabs.map { it.route }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                if (tab.route == Routes.INBOX && reviewCount > 0) {
                                    BadgedBox(badge = { Badge { Text("$reviewCount") } }) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
            enterTransition = { fadeIn(tween(180)) + scaleIn(tween(220), initialScale = .98f) },
            exitTransition = { fadeOut(tween(140)) + scaleOut(tween(140), targetScale = .99f) }
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(state, model, open, { navController.navigate(Routes.NEW) }, { parse(null) },
                    { navController.navigate(Routes.INBOX) }, { navController.navigate(Routes.PLATFORMS) })
            }
            composable(Routes.INBOX) {
                InboxScreen(state, model, open, parse)
            }
            composable(Routes.PARSE) {
                val editor = viewModel {
                    ParseEditor(container.capture,
                        resolveParseShare(share?.sharedSubject, share?.sharedText, share?.sharedImageUri), sourceLog)
                }
                QuickParseScreen(editor, back, home)
            }
            composable(Routes.NEW) {
                val editor = viewModel {
                    TaskEditor(container.taskRepository, DdlTaskEntity(
                        title = "", courseName = "", deadlineEpochMillis = endOfDay(1),
                        strongReminderEnabled = state.settings.reminderSettings.globalStrongReminderEnabled
                    ))
                }
                TaskDetailScreen(editor, state.platforms, back, home)
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    container = container,
                    settings = state.settings,
                    platforms = state.platforms,
                    onOpenPlatformManager = { navController.navigate(Routes.PLATFORMS) }
                )
            }

            composable(Routes.PLATFORMS) {
                PlatformManagerScreen(
                    repository = container.platformRepository,
                    allPlatforms = state.platforms,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument("taskId") { type = NavType.LongType })
            ) { entry ->
                val id = requireNotNull(entry.arguments).getLong("taskId")
                val task = state.tasks.find { it.id == id }
                if (task == null) {
                    LaunchedEffect(id) { back() }
                } else {
                    val editor = viewModel { TaskEditor(container.taskRepository, task) }
                    TaskDetailScreen(editor, state.platforms, back, back)
                }
            }
        }
    }

    startupUpdateRelease?.let { release ->
        AppUpdateDialog(
            release = release,
            updateManager = container.appUpdateManager,
            onDismiss = { startupUpdateRelease = null },
            onSkipVersion = { versionCode ->
                scope.launch {
                    container.settingsRepository.setIgnoredUpdateVersion(versionCode)
                }
            }
        )
    }
}
