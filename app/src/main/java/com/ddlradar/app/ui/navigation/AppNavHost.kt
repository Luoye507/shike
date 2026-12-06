package com.ddlradar.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ddlradar.app.IncomingNavigationEvent
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.ui.common.AppUpdateDialog
import com.ddlradar.app.ui.dashboard.DashboardScreen
import com.ddlradar.app.ui.detail.TaskDetailScreen
import com.ddlradar.app.ui.inbox.InboxScreen
import com.ddlradar.app.ui.parse.QuickParseScreen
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

    val allTasks by container.taskRepository.observeAllTasks().collectAsState(initial = emptyList())
    val reviewCount = remember(allTasks) { allTasks.count { it.status == TaskStatus.NEEDS_REVIEW } }

    val scope = rememberCoroutineScope()
    var pendingShareSubject by remember { mutableStateOf<String?>(null) }
    var pendingShareText by remember { mutableStateOf<String?>(null) }
    var pendingShareImageUri by remember { mutableStateOf<String?>(null) }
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
                pendingShareSubject = event.sharedSubject
                pendingShareText = event.sharedText
                pendingShareImageUri = event.sharedImageUri
                navController.navigate(Routes.PARSE) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                }
            }
        }
        onConsumeEvent()
    }

    val tabs = listOf(
        BottomTab(Routes.DASHBOARD, "看板", Icons.Rounded.Dashboard),
        BottomTab(Routes.INBOX, "收件箱", Icons.Rounded.Inbox),
        BottomTab(Routes.PARSE, "AI 识别", Icons.Rounded.AutoAwesome),
        BottomTab(Routes.SETTINGS, "设置", Icons.Rounded.Settings)
    )

    val showBottomBar = currentRoute in tabs.map { it.route }

    Scaffold(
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
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    container = container,
                    onOpenTask = { id -> navController.navigate(Routes.detail(id)) },
                    onNavigateToParse = {
                        navController.navigate(Routes.PARSE) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToInbox = {
                        navController.navigate(Routes.INBOX) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToPlatforms = { navController.navigate(Routes.PLATFORMS) }
                )
            }

            composable(Routes.INBOX) {
                InboxScreen(
                    container = container,
                    onOpenTask = { id -> navController.navigate(Routes.detail(id)) }
                )
            }

            composable(Routes.PARSE) {
                QuickParseScreen(
                    container = container,
                    prefillSubject = pendingShareSubject,
                    prefillText = pendingShareText,
                    prefillImageUri = pendingShareImageUri,
                    onClearPrefill = {
                        pendingShareSubject = null
                        pendingShareText = null
                        pendingShareImageUri = null
                    },
                    onSavedAndOpenTask = { id -> navController.navigate(Routes.detail(id)) },
                    onBatchSavedGoDashboard = {
                        navController.navigate(Routes.DASHBOARD) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToSettings = {
                        navController.navigate(Routes.SETTINGS) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    container = container,
                    onOpenPlatformManager = { navController.navigate(Routes.PLATFORMS) }
                )
            }

            composable(Routes.PLATFORMS) {
                PlatformManagerScreen(
                    container = container,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument("taskId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("taskId") ?: -1L
                TaskDetailScreen(
                    taskId = id,
                    container = container,
                    onBack = { navController.popBackStack() }
                )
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
