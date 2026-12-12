package com.ddlradar.app.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ddlradar.app.BuildConfig
import com.ddlradar.app.data.prefs.UpdateConfig
import com.ddlradar.app.data.prefs.UpdateSourceMode
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.ui.common.AppUpdateDialog
import com.ddlradar.app.ui.common.ExpandableSection
import kotlinx.coroutines.launch
import com.ddlradar.app.update.UpdateCheckResult
import com.ddlradar.app.update.UpdateReleaseInfo

@Composable
internal fun UpdateSettings(container: AppContainer, config: UpdateConfig) {
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(config.sourceMode) }
    var url by rememberSaveable { mutableStateOf(config.customManifestUrl) }
    var repo by rememberSaveable { mutableStateOf(config.githubRepo) }
    var mirror by rememberSaveable { mutableStateOf(config.githubMirrorPrefix) }
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var release by remember { mutableStateOf<UpdateReleaseInfo?>(null) }
    val draft = config.copy(sourceMode = mode, customManifestUrl = url.trim(), githubRepo = repo.trim(),
        githubMirrorPrefix = mirror.trim(), ignoredVersionCode = 0)

    ExpandableSection("应用更新", "当前版本 ${BuildConfig.VERSION_NAME}", Icons.Rounded.SystemUpdate) {
        SwitchRow("启动时检查更新", config.autoCheckOnStart) { enabled ->
            scope.launch { container.settingsRepository.saveUpdateConfig(config.copy(autoCheckOnStart = enabled)) }
        }
        Button(onClick = {
            checking = true
            message = null
            scope.launch {
                try {
                    container.settingsRepository.saveUpdateConfig(draft)
                    message = when (val result = container.appUpdateManager.checkForUpdate(draft)) {
                        is UpdateCheckResult.Available -> {
                            release = result.release
                            "发现新版本 v${result.release.versionName}"
                        }
                        is UpdateCheckResult.UpToDate -> "当前已是最新版本"
                        is UpdateCheckResult.NotConfigured -> "请填写有效的更新源"
                        is UpdateCheckResult.Error -> "检查失败 · ${result.message}"
                    }
                } finally {
                    checking = false
                }
            }
        }, enabled = draft.isConfigured && !checking, modifier = Modifier.fillMaxWidth()) {
            Text(if (checking) "检查中…" else "检查更新")
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        HorizontalDivider()
        Text("更新源", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            UpdateSourceMode.entries.forEach { option ->
                FilterChip(mode == option, { mode = option }, { Text(option.label) })
            }
        }
        if (mode == UpdateSourceMode.CUSTOM_JSON) {
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(),
                label = { Text("update.json 地址") }, singleLine = true)
            Text("局域网更新时，在电脑运行 scripts/serve-ota.ps1，填入它显示的地址。可将 APK 和清单放在同一目录。",
                style = MaterialTheme.typography.bodySmall)
        } else {
            OutlinedTextField(repo, { repo = it }, Modifier.fillMaxWidth(),
                label = { Text("GitHub 仓库") }, singleLine = true)
            OutlinedTextField(mirror, { mirror = it }, Modifier.fillMaxWidth(),
                label = { Text("下载代理前缀（选填）") }, singleLine = true)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                listOf("直连" to "", "ghfast.top" to "https://ghfast.top/", "gh-proxy.com" to "https://gh-proxy.com/")
                    .forEach { (label, prefix) ->
                        FilterChip(mirror.trim().trimEnd('/') == prefix.trimEnd('/'), { mirror = prefix }, { Text(label) })
                    }
            }
        }
        OutlinedButton(onClick = {
            scope.launch {
                container.settingsRepository.saveUpdateConfig(draft)
                message = "已保存更新源"
            }
        }, enabled = draft.isConfigured && !checking) { Text("保存更新源") }
    }
    release?.let {
        AppUpdateDialog(release = it, updateManager = container.appUpdateManager, onDismiss = { release = null },
            onSkipVersion = { code -> scope.launch { container.settingsRepository.setIgnoredUpdateVersion(code) } })
    }
}
