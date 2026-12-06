package com.ddlradar.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.reminder.PermissionHelper

@Composable
fun NotificationOnboardingDialog(
    platforms: List<PlatformConfigEntity>,
    onOpenPlatformManager: () -> Unit,
    onDismissLater: () -> Unit,
    onConfirmDone: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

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

    val nativeApps = remember(platforms, resumeTick) {
        platforms
            .filter { it.type == PlatformType.NATIVE_APP && it.isEnabled && it.packageName.isNotBlank() }
            .map { p -> p to PermissionHelper.isAppInstalled(context, p.packageName) }
            .sortedWith(compareByDescending<Pair<PlatformConfigEntity, Boolean>> { it.second }.thenBy { it.first.id })
    }
    val installedApps = remember(nativeApps) { nativeApps.filter { it.second } }
    val uninstalledApps = remember(nativeApps) { nativeApps.filter { !it.second } }
    var showUninstalled by remember { mutableStateOf(installedApps.isEmpty()) }

    AlertDialog(
        onDismissRequest = onDismissLater,
        icon = {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "开启常用平台通知，自动捕获作业 DDL",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "拾刻通过读取手机通知栏自动识别作业、实验、考试和截止时间。请完成以下两步设置，即可全自动防漏捕获：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Step 1: DDL Radar Notification Listener permission
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (listenerGranted) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (listenerGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = if (listenerGranted) Color(0xFF15803D) else Color(0xFFB45309)
                            )
                            Column {
                                Text(
                                    text = "第 1 步：开启本 App 通知监听权",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = if (listenerGranted) "已授权，正在自动监听作业通知" else "授权后才能自动读取通知栏中的作业推送",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF334155)
                                )
                            }
                        }
                        if (!listenerGranted) {
                            Button(
                                onClick = {
                                    context.startActivity(PermissionHelper.notificationListenerSettingsIntent())
                                }
                            ) {
                                Text("去授权")
                            }
                        }
                    }
                }

                // Step 2: Turn on notifications for Learning/Chat Apps themselves
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "第 2 步：打开常用平台自身的系统通知",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "如果学习通、雨课堂或微信/QQ 之前关闭了通知，系统通知栏收不到推送，本助手也无法自动捕获。点击下方按钮可一键直达各 App 系统通知设置：",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val visibleApps = if (showUninstalled) nativeApps else installedApps
                        visibleApps.forEachIndexed { index, (platform, installed) ->
                            if (index > 0) HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = platform.name,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (installed) Color(0xFFDBEAFE) else MaterialTheme.colorScheme.surface
                                        ) {
                                            Text(
                                                text = if (installed) "已安装" else "未安装",
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (installed) Color(0xFF1D4ED8) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (platform.isChatApp) {
                                            "请开启「新消息通知」并勾选「通知显示消息详情」"
                                        } else {
                                            "请打开「允许通知」，作业发布即刻自动入库"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        PermissionHelper.openAppNotificationSettings(
                                            context = context,
                                            packageName = platform.packageName,
                                            appName = platform.name
                                        )
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.NotificationsNone,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("开通知")
                                }
                            }
                        }

                        if (uninstalledApps.isNotEmpty() && installedApps.isNotEmpty()) {
                            TextButton(
                                onClick = { showUninstalled = !showUninstalled },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (showUninstalled) "收起未安装的内置平台"
                                    else "展开其余 ${uninstalledApps.size} 个未安装的内置平台"
                                )
                            }
                        }
                    }
                }

                // Helpful tip for WeChat/QQ & custom platforms
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TipsAndUpdates,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "贴士：微信/QQ 课程群请关闭“消息免打扰”并开启“通知显示消息详情”；学校自研 App、教务网页或微信小程序可在「自定义平台管理」中自由添加。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenPlatformManager,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("管理 / 自定义添加更多 App、网页或小程序")
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirmDone) {
                Text("我已开启，开始使用")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissLater) {
                Text("稍后再说")
            }
        }
    )
}
