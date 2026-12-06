package com.ddlradar.app.ui.parse

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.parser.ExtractionOutcome
import com.ddlradar.app.parser.ImageEncodingHelper
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.parser.ParsedTaskCandidate
import com.ddlradar.app.ui.common.CountdownFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickParseScreen(
    container: AppContainer,
    prefillSubject: String?,
    prefillText: String?,
    prefillImageUri: String?,
    onClearPrefill: () -> Unit,
    onSavedAndOpenTask: (Long) -> Unit,
    onBatchSavedGoDashboard: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val platforms by container.platformRepository.observeEnabled().collectAsState(initial = emptyList())
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = null)

    var titleInput by remember { mutableStateOf("") }
    var textInput by remember { mutableStateOf("") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedPlatformId by remember { mutableStateOf<Long?>(null) }
    var isParsing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var previewCandidates by remember { mutableStateOf<List<ParsedTaskCandidate>>(emptyList()) }
    var selectedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            statusMessage = "已加载截图，点击下方按钮使用多模态 AI 识别图片中的作业 DDL"
        }
    }

    LaunchedEffect(selectedImageUri) {
        val uri = selectedImageUri
        previewBitmap = if (uri != null) {
            ImageEncodingHelper.loadPreviewBitmap(context, uri)
        } else {
            null
        }
    }

    LaunchedEffect(prefillSubject, prefillText, prefillImageUri) {
        if (!prefillText.isNullOrBlank() || !prefillSubject.isNullOrBlank() || !prefillImageUri.isNullOrBlank()) {
            if (!prefillSubject.isNullOrBlank()) titleInput = prefillSubject
            if (!prefillText.isNullOrBlank()) textInput = prefillText
            if (!prefillImageUri.isNullOrBlank()) {
                selectedImageUri = Uri.parse(prefillImageUri)
                statusMessage = "已接收分享截图，点击「强制 AI 解析」或「智能解析」立即识图提取 DDL"
            }
            onClearPrefill()
        }
    }

    fun runParse(forceAi: Boolean) {
        val currentImageUri = selectedImageUri
        if (textInput.isBlank() && currentImageUri == null) {
            Toast.makeText(context, "请先粘贴通知正文，或选择一张作业/通知截图", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            isParsing = true
            statusMessage = null
            previewCandidates = emptyList()
            selectedIndices = emptySet()

            val currentSettings = container.settingsRepository.getSettingsSnapshot()
            if ((forceAi || currentImageUri != null) && !currentSettings.aiConfig.isConfigured) {
                isParsing = false
                statusMessage = if (currentImageUri != null) {
                    "截图识图需要配置支持视觉的 AI 模型（如 Gemini 2.5 Flash、通义 Qwen-VL、GPT-4o-mini），请先前往「设置」填入 API Key。"
                } else {
                    "尚未配置自定义 AI API Key，请先前往「设置」填入，或使用本地规则解析。"
                }
                return@launch
            }

            var encodedImage: String? = null
            if (currentImageUri != null) {
                val encodedResult = ImageEncodingHelper.encodeUriToDataUrl(context, currentImageUri)
                if (encodedResult.isFailure) {
                    isParsing = false
                    statusMessage = "读取图片失败：${encodedResult.exceptionOrNull()?.message ?: "请重新选择截图"}"
                    return@launch
                }
                encodedImage = encodedResult.getOrNull()
            }

            val msg = IncomingMessage(
                title = titleInput.trim(),
                content = textInput.trim(),
                postedAtMillis = System.currentTimeMillis(),
                forcedPlatformId = selectedPlatformId,
                isManualInput = true,
                imageBase64DataUrl = encodedImage
            )
            val outcome = container.extractionPipeline.extract(
                message = msg,
                platforms = container.platformRepository.getAll(),
                settings = currentSettings,
                forceAi = forceAi || encodedImage != null
            )
            when (outcome) {
                is ExtractionOutcome.Success -> {
                    previewCandidates = outcome.candidates
                    selectedIndices = outcome.candidates.indices.toSet()
                    statusMessage = if (outcome.candidates.size > 1) {
                        "批量解析成功：共识别出 ${outcome.candidates.size} 条 DDL，勾选后可一键批量入库"
                    } else {
                        "解析成功（${outcome.candidate.task.parseSource.label}）：${outcome.candidate.summaryNote}"
                    }
                }
                is ExtractionOutcome.RejectedByAi -> {
                    statusMessage = "AI 判定该内容不包含明确 DDL：${outcome.reason}"
                }
                is ExtractionOutcome.RejectedByNoise -> {
                    statusMessage = "未提取到有效 DDL：${outcome.reason}"
                }
                is ExtractionOutcome.Failed -> {
                    previewCandidates = outcome.fallbackCandidates
                    selectedIndices = outcome.fallbackCandidates.indices.toSet()
                    statusMessage = outcome.reason
                }
            }
            isParsing = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("AI 文本与截图解析台", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (settings?.aiConfig?.isConfigured == true) {
                                "已连接 ${settings?.aiConfig?.modelName} · 支持批量拆解与识图"
                            } else {
                                "未配置 AI Key，当前支持本地规则单条/批量拆解"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = {
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    label = { Text("相册选截图识图") },
                    leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (clip.isBlank()) {
                            Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                        } else {
                            textInput = clip
                        }
                    },
                    label = { Text("粘贴剪贴板") },
                    leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = {
                        titleInput = "本周课程任务汇总"
                        textInput = """
                            @所有人 本周截止事项提醒：
                            1. 《高等数学》第8章习题请于明天23:59前提交至学习通作业区；
                            2. 《大学物理实验》示波器实验报告后天18:00前交PDF至助教邮箱，命名：学号-姓名-实验4；
                            3. 《大学英语》Unit5 在线测验本周日22:00前在 U校园 完成。
                        """.trimIndent()
                    },
                    label = { Text("示例：多条群公告") }
                )
                AssistChip(
                    onClick = {
                        titleInput = "教务处通知"
                        textInput = "【选课通知】2026-2027学年春季学期专业选修课选课将于12月12日 17:00截止，请登录教务系统完成选课与教学评教。"
                    },
                    label = { Text("示例：教务网页") }
                )
                AssistChip(
                    onClick = {
                        titleInput = "服务通知"
                        textInput = "[小程序] 班级小管家：请各位同学今晚23:59前提交《线性代数》第八章习题拍照打卡。"
                    },
                    label = { Text("示例：小程序通知") }
                )
            }

            if (selectedImageUri != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "已附带待识别截图（多模态 AI 识图）",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = {
                                    selectedImageUri = null
                                    previewBitmap = null
                                }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "移除截图")
                            }
                        }
                        previewBitmap?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "待识别截图预览",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Text(
                            "提示：请在设置中使用支持视觉的模型（如 gemini-2.5-flash、qwen-vl-plus、gpt-4o-mini），可直接识别群聊截图或作业清单表。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text("群名 / 通知标题（选填，辅助判断课程）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                label = { Text("粘贴杂乱群消息、教务公告或网页链接") },
                minLines = 5,
                maxLines = 9,
                modifier = Modifier.fillMaxWidth()
            )

            Text("关联平台（留空将自动识别 App / 网页 / 小程序）", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedPlatformId == null,
                    onClick = { selectedPlatformId = null },
                    label = { Text("自动识别") }
                )
                platforms.forEach { p ->
                    FilterChip(
                        selected = selectedPlatformId == p.id,
                        onClick = { selectedPlatformId = p.id },
                        label = {
                            Text(
                                when (p.type) {
                                    PlatformType.WEBSITE -> "${p.name}·网页"
                                    PlatformType.MINI_PROGRAM -> "${p.name}·小程序"
                                    PlatformType.NATIVE_APP -> p.name
                                }
                            )
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { runParse(forceAi = false) },
                    enabled = !isParsing,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isParsing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("智能解析")
                }

                OutlinedButton(
                    onClick = { runParse(forceAi = true) },
                    enabled = !isParsing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("强制 AI 解析")
                }
            }

            if (settings?.aiConfig?.isConfigured != true) {
                AssistChip(
                    onClick = onNavigateToSettings,
                    label = { Text("去配置自定义 AI API Key（支持 DeepSeek / 通义 / Gemini / OpenAI）") }
                )
            }

            if (statusMessage != null) {
                Text(
                    text = statusMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (previewCandidates.isNotEmpty()) {
                if (previewCandidates.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已拆解 ${previewCandidates.size} 条 DDL（已勾选 ${selectedIndices.size} 条）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                selectedIndices = if (selectedIndices.size == previewCandidates.size) {
                                    emptySet()
                                } else {
                                    previewCandidates.indices.toSet()
                                }
                            }
                        ) {
                            Text(if (selectedIndices.size == previewCandidates.size) "取消全选" else "全选")
                        }
                    }
                }

                previewCandidates.forEachIndexed { idx, candidate ->
                    val task = candidate.task
                    val checked = idx in selectedIndices
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (checked) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (previewCandidates.size > 1) "任务 ${idx + 1} · ${task.courseName}" else "结构化提取预览",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (previewCandidates.size > 1) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedIndices = if (isChecked) selectedIndices + idx else selectedIndices - idx
                                        }
                                    )
                                }
                            }
                            if (previewCandidates.size == 1) {
                                PreviewField("课程名称", task.courseName)
                            }
                            PreviewField("任务标题", "${task.title}（${task.taskType.label}）")
                            PreviewField(
                                "截止时间",
                                "${CountdownFormatter.formatDeadlineFull(task.deadlineEpochMillis)}（${CountdownFormatter.formatRemainingShort(task.deadlineEpochMillis)}）"
                            )
                            PreviewField("归属平台", "${task.sourcePlatformName}（${task.sourcePlatformType.label}）")
                            if (task.locationOrPlatform.isNotBlank()) PreviewField("地点/提交处", task.locationOrPlatform)
                            if (task.submissionRequirement.isNotBlank()) PreviewField("提交要求", task.submissionRequirement)
                            if (task.sourceUrl.isNotBlank()) PreviewField("直达链接", task.sourceUrl)
                        }
                    }
                }

                Button(
                    enabled = selectedIndices.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            val chosen = previewCandidates.filterIndexed { i, _ -> i in selectedIndices }
                            var firstId: Long? = null
                            chosen.forEach { cand ->
                                val (id, _) = container.taskRepository.upsertCapturedTask(
                                    cand.task,
                                    cand.isExtensionUpdate
                                )
                                if (firstId == null) firstId = id
                            }
                            if (chosen.size == 1 && firstId != null) {
                                Toast.makeText(context, "已加入倒计时看板并设置提醒", Toast.LENGTH_SHORT).show()
                                onSavedAndOpenTask(firstId!!)
                            } else {
                                Toast.makeText(
                                    context,
                                    "已批量入库 ${chosen.size} 条 DDL 并编排提醒",
                                    Toast.LENGTH_SHORT
                                ).show()
                                previewCandidates = emptyList()
                                selectedIndices = emptySet()
                                selectedImageUri = null
                                previewBitmap = null
                                onBatchSavedGoDashboard()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (previewCandidates.size > 1) {
                            "批量入库已选 ${selectedIndices.size} 条并开启提醒"
                        } else {
                            "确认入库并开启提醒"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewField(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "$label：",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(86.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
    }
}
