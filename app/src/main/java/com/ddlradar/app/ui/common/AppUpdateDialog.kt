package com.ddlradar.app.ui.common

import android.widget.Toast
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ddlradar.app.BuildConfig
import com.ddlradar.app.update.ApkInstaller
import com.ddlradar.app.update.AppUpdateManager
import com.ddlradar.app.update.DownloadProgress
import com.ddlradar.app.update.UpdateReleaseInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private sealed interface UpdateDownloadStage {
    data object Idle : UpdateDownloadStage
    data class Downloading(val progress: DownloadProgress) : UpdateDownloadStage
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadStage
    data class Error(val message: String) : UpdateDownloadStage
}

@Composable
fun AppUpdateDialog(
    release: UpdateReleaseInfo,
    updateManager: AppUpdateManager,
    onDismiss: () -> Unit,
    onSkipVersion: (Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var stage by remember(release.downloadUrl) { mutableStateOf<UpdateDownloadStage>(UpdateDownloadStage.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var autoLaunchedInstaller by remember(release.downloadUrl) { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val canInstall = remember(resumeTick) { ApkInstaller.canRequestPackageInstalls(context) }

    fun launchInstaller(apkFile: File) {
        val result = ApkInstaller.installApk(context, apkFile)
        if (result.isFailure) {
            Toast.makeText(
                context,
                "调起安装失败：${result.exceptionOrNull()?.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Auto-launch installer right after download completes or once unknown-sources permission is granted
    LaunchedEffect(stage, canInstall) {
        val ready = stage as? UpdateDownloadStage.ReadyToInstall ?: return@LaunchedEffect
        if (canInstall && !autoLaunchedInstaller) {
            autoLaunchedInstaller = true
            launchInstaller(ready.apkFile)
        }
    }

    fun startDownload() {
        downloadJob?.cancel()
        autoLaunchedInstaller = false
        stage = UpdateDownloadStage.Downloading(DownloadProgress(0L, release.fileSizeBytes))
        downloadJob = scope.launch {
            val res = updateManager.downloadApk(context, release) { progress ->
                stage = UpdateDownloadStage.Downloading(progress)
            }
            res.fold(
                onSuccess = { apkFile ->
                    stage = UpdateDownloadStage.ReadyToInstall(apkFile)
                },
                onFailure = { err ->
                    if (err is CancellationException) {
                        stage = UpdateDownloadStage.Idle
                    } else {
                        stage = UpdateDownloadStage.Error(err.message ?: "下载安装包失败，请检查网络")
                    }
                }
            )
        }
    }

    val dismissAllowed = !release.forceUpdate && stage !is UpdateDownloadStage.Downloading

    AlertDialog(
        onDismissRequest = {
            if (dismissAllowed) onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "发现新版本 v${release.versionName}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "当前 v${BuildConfig.VERSION_NAME} → 新版 v${release.versionName}" +
                        if (release.fileSizeBytes > 0L) " · ${AppUpdateManager.formatBytes(release.fileSizeBytes)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (release.sourceLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = release.sourceLabel,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    if (release.sha256.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFDCFCE7)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = Color(0xFF15803D),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "SHA-256 校验",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF15803D)
                                )
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("更新日志", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = release.changelog,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                when (val current = stage) {
                    is UpdateDownloadStage.Idle -> Unit

                    is UpdateDownloadStage.Downloading -> {
                        val frac = current.progress.fraction
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "正在下载安装包…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (frac != null) {
                                        "${(frac * 100).toInt()}%（${AppUpdateManager.formatBytes(current.progress.bytesRead)} / ${AppUpdateManager.formatBytes(current.progress.totalBytes)}）"
                                    } else {
                                        "已下载 ${AppUpdateManager.formatBytes(current.progress.bytesRead)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (frac != null) {
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }

                    is UpdateDownloadStage.ReadyToInstall -> {
                        if (!canInstall) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7))
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFFB45309))
                                    Text(
                                        text = "安装包已下载并校验通过！请开启「允许来自此来源的应用」权限，返回后将自动调起安装。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF78350F)
                                    )
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (release.sha256.isNotBlank()) "下载完成且 SHA-256 校验通过，可立即安装。" else "安装包已就绪，点击下方按钮安装。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF15803D)
                                )
                            }
                        }
                    }

                    is UpdateDownloadStage.Error -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Text(
                                text = current.message,
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (val current = stage) {
                is UpdateDownloadStage.Idle -> {
                    Button(onClick = { startDownload() }) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("立即更新")
                    }
                }
                is UpdateDownloadStage.Downloading -> {
                    OutlinedButton(
                        onClick = {
                            downloadJob?.cancel()
                            stage = UpdateDownloadStage.Idle
                        }
                    ) {
                        Text("取消下载")
                    }
                }
                is UpdateDownloadStage.ReadyToInstall -> {
                    if (!canInstall) {
                        Button(
                            onClick = { ApkInstaller.openUnknownSourcesSettings(context) }
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("去开启安装权限")
                        }
                    } else {
                        Button(
                            onClick = { launchInstaller(current.apkFile) }
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("立即安装")
                        }
                    }
                }
                is UpdateDownloadStage.Error -> {
                    Button(onClick = { startDownload() }) {
                        Text("重试下载")
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (stage is UpdateDownloadStage.Idle || stage is UpdateDownloadStage.Error) {
                    TextButton(
                        onClick = {
                            if (!ApkInstaller.openInBrowser(context, release.downloadUrl)) {
                                Toast.makeText(context, "无法打开系统浏览器", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("浏览器下载")
                    }
                }
                if (dismissAllowed) {
                    if (stage is UpdateDownloadStage.Idle && release.versionCode > 0) {
                        TextButton(
                            onClick = {
                                onSkipVersion(release.versionCode)
                                onDismiss()
                            }
                        ) {
                            Text("跳过此版")
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text("稍后")
                    }
                }
            }
        }
    )
}
