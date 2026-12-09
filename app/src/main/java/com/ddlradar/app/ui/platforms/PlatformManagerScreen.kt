package com.ddlradar.app.ui.platforms

import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.reminder.PermissionHelper
import com.ddlradar.app.service.SourceJumpRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlatformManagerScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allPlatforms by container.platformRepository.observeAll().collectAsState(initial = emptyList())

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(PlatformType.NATIVE_APP, PlatformType.WEBSITE, PlatformType.MINI_PROGRAM)
    val currentType = tabs[selectedTab]

    var editingPlatform by remember { mutableStateOf<PlatformConfigEntity?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }

    val filtered = remember(allPlatforms, currentType) {
        allPlatforms.filter { it.type == currentType }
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
                        Text("自定义平台管理", fontWeight = FontWeight.Bold)
                        Text(
                            "支持自由添加原生 App、高校网页与微信/支付宝/QQ 小程序",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingPlatform = null
                    showEditorDialog = true
                }
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "新增自定义平台")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                tabs.forEachIndexed { index, type ->
                    val count = allPlatforms.count { it.type == type }
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text("${type.label} ($count)") }
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    val tip = when (currentType) {
                        PlatformType.NATIVE_APP ->
                            "勾选监听开关后，系统通知栏收到该 App 通知将自动解析；也可点右下角「+」添加学校自研 App、头歌、蓝墨云班课等任意应用。"
                        PlatformType.WEBSITE ->
                            "添加本校教务系统、PTA、Canvas、Moodle、洛谷等网页入口与关键词；群通知或粘贴文本命中关键词/域名时自动归类并支持一键浏览器直达。"
                        PlatformType.MINI_PROGRAM ->
                            "添加班级小管家、雨课堂小程序、校园微服务、问卷星等小程序；填了直达短链/Scheme 可直接唤起，未填时自动复制小程序名并拉起微信/支付宝/QQ。"
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = tip,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                items(filtered, key = { it.id }) { platform ->
                    PlatformConfigCard(
                        platform = platform,
                        onToggleEnabled = { enabled ->
                            scope.launch { container.platformRepository.setEnabled(platform, enabled) }
                        },
                        onToggleListen = { listen ->
                            scope.launch { container.platformRepository.setListenNotifications(platform, listen) }
                        },
                        onTestJump = {
                            SourceJumpRouter.jumpToPlatformHomework(context, platform, showToast = true)
                        },
                        onOpenSystemNotification = {
                            PermissionHelper.openAppNotificationSettings(
                                context = context,
                                packageName = platform.packageName,
                                appName = platform.name
                            )
                        },
                        onEdit = {
                            editingPlatform = platform
                            showEditorDialog = true
                        },
                        onDelete = {
                            scope.launch {
                                val deleted = container.platformRepository.deleteCustomPlatform(platform)
                                if (deleted) {
                                    Toast.makeText(context, "已删除「${platform.name}」", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showEditorDialog) {
        PlatformEditorDialog(
            initialPlatform = editingPlatform,
            defaultType = currentType,
            onDismiss = { showEditorDialog = false },
            onSave = { updated ->
                scope.launch {
                    container.platformRepository.savePlatform(updated)
                    Toast.makeText(context, "已保存平台「${updated.name}」", Toast.LENGTH_SHORT).show()
                    showEditorDialog = false
                }
            }
        )
    }
}

@Composable
private fun PlatformConfigCard(
    platform: PlatformConfigEntity,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleListen: (Boolean) -> Unit,
    onTestJump: () -> Unit,
    onOpenSystemNotification: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val icon = when (platform.type) {
        PlatformType.NATIVE_APP -> Icons.Rounded.PhoneAndroid
        PlatformType.WEBSITE -> Icons.Rounded.Language
        PlatformType.MINI_PROGRAM -> Icons.Rounded.Widgets
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(platform.name, style = MaterialTheme.typography.titleMedium)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (platform.isBuiltIn) "内置" else "自定义",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        val subtitle = when (platform.type) {
                            PlatformType.NATIVE_APP -> platform.packageName.ifBlank { "未填写包名" }
                            PlatformType.WEBSITE -> platform.targetUrlOrScheme.ifBlank { "未配置入口网址（点击编辑填入）" }
                            PlatformType.MINI_PROGRAM -> {
                                val host = platform.hostApp.label
                                val link = platform.targetUrlOrScheme.ifBlank { "宿主辅助打开" }
                                "$host · $link"
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(checked = platform.isEnabled, onCheckedChange = onToggleEnabled)
            }

            if (platform.matchKeywords.isNotBlank()) {
                Text(
                    text = "匹配关键词：${platform.matchKeywords}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (platform.type == PlatformType.NATIVE_APP && platform.isEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (platform.isChatApp) "监听通知（聊天群白名单防误报）" else "监听系统通知",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Switch(checked = platform.listenNotifications, onCheckedChange = onToggleListen)
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (platform.type == PlatformType.NATIVE_APP && platform.packageName.isNotBlank()) {
                    AssistChip(
                        onClick = onOpenSystemNotification,
                        label = { Text("开系统通知") },
                        leadingIcon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                AssistChip(
                    onClick = onTestJump,
                    label = { Text("直达作业页") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = onEdit,
                    label = { Text("编辑") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                if (!platform.isBuiltIn) {
                    AssistChip(
                        onClick = onDelete,
                        label = { Text("删除") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlatformEditorDialog(
    initialPlatform: PlatformConfigEntity?,
    defaultType: PlatformType,
    onDismiss: () -> Unit,
    onSave: (PlatformConfigEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var type by remember { mutableStateOf(initialPlatform?.type ?: defaultType) }
    var name by remember { mutableStateOf(initialPlatform?.name.orEmpty()) }
    var packageName by remember { mutableStateOf(initialPlatform?.packageName.orEmpty()) }
    var hostApp by remember {
        mutableStateOf(
            initialPlatform?.hostApp?.takeIf { it != MiniProgramHost.NONE } ?: MiniProgramHost.WECHAT
        )
    }
    var targetUrlOrScheme by remember { mutableStateOf(initialPlatform?.targetUrlOrScheme.orEmpty()) }
    var matchKeywords by remember { mutableStateOf(initialPlatform?.matchKeywords.orEmpty()) }
    var listenNotifications by remember { mutableStateOf(initialPlatform?.listenNotifications ?: true) }
    var isChatApp by remember { mutableStateOf(initialPlatform?.isChatApp ?: false) }

    var showAppPicker by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialPlatform == null) "新增自定义平台" else "编辑平台配置") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialPlatform == null || !initialPlatform.isBuiltIn) {
                    Text("平台类型", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlatformType.entries.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t.label) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = {
                        Text(
                            when (type) {
                                PlatformType.NATIVE_APP -> "应用名称（如 今日校园 / 头歌）"
                                PlatformType.WEBSITE -> "网页平台名称（如 本校教务系统 / PTA）"
                                PlatformType.MINI_PROGRAM -> "小程序名称（如 班级小管家 / 校园微服务）"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                when (type) {
                    PlatformType.NATIVE_APP -> {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    installedApps = loadLaunchableApps(context.packageManager)
                                    showAppPicker = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Apps, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("从手机已安装应用中选取")
                        }

                        OutlinedTextField(
                            value = packageName,
                            onValueChange = { packageName = it },
                            label = { Text("应用包名（如 com.chaoxing.mobile）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = targetUrlOrScheme,
                            onValueChange = { targetUrlOrScheme = it },
                            label = { Text("自定义 Deep Link / Scheme（选填）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("监听该应用系统通知", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = listenNotifications, onCheckedChange = { listenNotifications = it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("属于聊天群类应用（启用严格过滤）", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = isChatApp, onCheckedChange = { isChatApp = it })
                        }
                    }

                    PlatformType.WEBSITE -> {
                        OutlinedTextField(
                            value = targetUrlOrScheme,
                            onValueChange = { targetUrlOrScheme = it },
                            label = { Text("入口网址 URL（如 https://jwxt.xxx.edu.cn）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    PlatformType.MINI_PROGRAM -> {
                        Text("所属宿主平台", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(MiniProgramHost.WECHAT, MiniProgramHost.ALIPAY, MiniProgramHost.QQ).forEach { h ->
                                FilterChip(
                                    selected = hostApp == h,
                                    onClick = { hostApp = h },
                                    label = { Text(h.label) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = targetUrlOrScheme,
                            onValueChange = { targetUrlOrScheme = it },
                            label = { Text("直达短链 / Scheme（选填，如 wxaurl.cn / weixin:// / alipays://）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "提示：若小程序未提供外部短链，留空即可。点击跳转时将自动复制小程序名并打开宿主 App，下拉搜索一步直达。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = matchKeywords,
                    onValueChange = { matchKeywords = it },
                    label = { Text("自动识别关键词（逗号分隔，用于从群消息/通知自动归类）") },
                    singleLine = false,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val entity = (initialPlatform ?: PlatformConfigEntity(name = name.trim(), type = type)).copy(
                        name = name.trim(),
                        type = type,
                        packageName = if (type == PlatformType.NATIVE_APP) packageName.trim() else "",
                        hostApp = if (type == PlatformType.MINI_PROGRAM) hostApp else MiniProgramHost.NONE,
                        targetUrlOrScheme = targetUrlOrScheme.trim(),
                        matchKeywords = matchKeywords.trim(),
                        listenNotifications = if (type == PlatformType.NATIVE_APP) listenNotifications else false,
                        isChatApp = if (type == PlatformType.NATIVE_APP) isChatApp else false
                    )
                    onSave(entity)
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (showAppPicker) {
        var search by remember { mutableStateOf("") }
        val visibleApps = remember(installedApps, search) {
            if (search.isBlank()) installedApps
            else installedApps.filter {
                it.label.contains(search, ignoreCase = true) ||
                    it.packageName.contains(search, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("选择手机已安装应用") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("搜索应用名或包名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(visibleApps, key = { it.packageName }) { app ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (name.isBlank()) name = app.label
                                        packageName = app.packageName
                                        if (matchKeywords.isBlank()) matchKeywords = app.label
                                        showAppPicker = false
                                    }
                                    .padding(vertical = 10.dp)
                            ) {
                                Text(app.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppPicker = false }) { Text("关闭") }
            }
        )
    }
}

private suspend fun loadLaunchableApps(pm: PackageManager): List<InstalledAppInfo> =
    withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(launcherIntent, 0)
            .map { resolveInfo ->
                InstalledAppInfo(
                    label = resolveInfo.loadLabel(pm)?.toString().orEmpty()
                        .ifBlank { resolveInfo.activityInfo.packageName },
                    packageName = resolveInfo.activityInfo.packageName
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label }
    }
