package com.ddlradar.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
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
    val installed = nativeApps.filter { it.second }.map { it.first }
    var showAll by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismissLater,
        icon = { Icon(Icons.Rounded.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("自动识别作业") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("拾刻在本机读取已选平台的通知，提取任务和截止时间。你也可以随时手动添加。")
                if (listenerGranted) {
                    Text("已允许读取通知", color = MaterialTheme.colorScheme.primary)
                } else {
                    Button(onClick = { context.startActivity(PermissionHelper.notificationListenerSettingsIntent()) },
                        modifier = Modifier.fillMaxWidth()) { Text("允许读取通知") }
                }
                HorizontalDivider()
                Text("开启课程应用的通知", style = MaterialTheme.typography.titleMedium)
                Text("微信和 QQ 需显示消息详情，并关闭课程群免打扰。", style = MaterialTheme.typography.bodyMedium)
                val visible = if (showAll) nativeApps.map { it.first } else installed
                visible.forEach { platform ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(platform.name, Modifier.weight(1f))
                        if (platform in installed) {
                            TextButton(onClick = {
                                PermissionHelper.openAppNotificationSettings(context, platform.packageName, platform.name)
                            }) { Text("通知设置") }
                        } else Text("未安装", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (installed.size < nativeApps.size) {
                    TextButton(onClick = { showAll = !showAll }) {
                        Text(if (showAll) "收起未安装应用" else "查看未安装的应用")
                    }
                }
                OutlinedButton(onOpenPlatformManager, Modifier.fillMaxWidth()) { Text("管理平台") }
            }
        },
        confirmButton = { TextButton(onConfirmDone) { Text("完成") } },
        dismissButton = { TextButton(onDismissLater) { Text("稍后再说") } }
    )
}
