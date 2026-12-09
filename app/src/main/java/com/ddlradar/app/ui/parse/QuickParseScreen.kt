package com.ddlradar.app.ui.parse

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.parser.ExtractionOutcome
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.parser.ParsedTaskCandidate
import com.ddlradar.app.ui.common.CountdownFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Calendar

private const val SHARED_IMAGE_MESSAGE = "当前为纯本地文本识别模式，请复制图片中的文字后粘贴到下方解析。"

internal data class ParseShareState(
    val subject: String = "",
    val text: String = "",
    val imageHint: String? = null,
    val shouldParse: Boolean = false
)

internal fun resolveParseShare(subject: String?, text: String?, imageUri: String?): ParseShareState {
    val sharedText = text.orEmpty().trim()
    return ParseShareState(
        subject = subject.orEmpty(),
        text = sharedText,
        imageHint = if (imageUri.isNullOrBlank()) null else SHARED_IMAGE_MESSAGE,
        shouldParse = sharedText.isNotBlank()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickParseScreen(
    container: AppContainer,
    prefillSubject: String?,
    prefillText: String?,
    prefillImageUri: String?,
    onClearPrefill: () -> Unit,
    onSavedAndOpenTask: (Long) -> Unit,
    onBatchSavedGoDashboard: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var titleInput by remember { mutableStateOf("") }
    var textInput by remember { mutableStateOf("") }
    var isParsing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var imageHint by remember { mutableStateOf<String?>(null) }
    var previewCandidates by remember { mutableStateOf<List<ParsedTaskCandidate>>(emptyList()) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(prefillSubject, prefillText, prefillImageUri) {
        if (prefillSubject != null || prefillText != null || prefillImageUri != null) {
            val share = resolveParseShare(prefillSubject, prefillText, prefillImageUri)
            titleInput = share.subject
            textInput = share.text
            imageHint = share.imageHint
            statusMessage = null
            previewCandidates = emptyList()
            onClearPrefill()
            if (share.shouldParse) {
                scope.launch {
                    parseText(context, container, share.subject, share.text,
                        onParsing = { isParsing = it },
                        onStatus = { statusMessage = it },
                        onCandidates = { previewCandidates = it })
                }
            }
        }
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
                        Text("本地识别", fontWeight = FontWeight.Bold)
                        Text(
                            text = "粘贴通知或群公告 · 纯本地毫秒级拆解",
                            style = MaterialTheme.typography.labelSmall,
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
            imageHint?.let { message ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Text(message, modifier = Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }

            if (textInput.isBlank() && previewCandidates.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "试试一键填入高校通知示例（离线毫秒解析）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AssistChip(
                                onClick = {
                                    titleInput = "学习通课程通知"
                                    textInput = "【数据结构】第4次实验报告请在明晚23:59前提交至学习通，需上传PDF格式并按学号+姓名命名。"
                                    previewCandidates = emptyList()
                                    statusMessage = null
                                },
                                label = { Text("单条作业示例", style = MaterialTheme.typography.labelSmall) }
                            )
                            AssistChip(
                                onClick = {
                                    titleInput = "计科2301班群"
                                    textInput = "本周作业汇总：\n1. 操作系统实验三代码报告，本周五22:00前在雨课堂提交\n2. 概率论第6章习题，下周一上课前交纸质版"
                                    previewCandidates = emptyList()
                                    statusMessage = null
                                },
                                label = { Text("多条群公告", style = MaterialTheme.typography.labelSmall) }
                            )
                            AssistChip(
                                onClick = {
                                    titleInput = "高等数学答疑群"
                                    textInput = "【高等数学】期中复习作业截止时间延期至后天23:59，请同学们按时提交。"
                                    previewCandidates = emptyList()
                                    statusMessage = null
                                },
                                label = { Text("延期通知", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it; previewCandidates = emptyList() },
                enabled = !isParsing && !isSaving,
                label = { Text("来源标题 / 群名（选填）") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it; previewCandidates = emptyList() },
                enabled = !isParsing && !isSaving,
                label = { Text("粘贴通知或作业文本") },
                placeholder = { Text("支持中文相对时间（如明晚8点、本周五、下周三）与多条编号公告批量拆解…") },
                minLines = 5,
                maxLines = 9,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    Row {
                        IconButton(enabled = !isParsing && !isSaving, onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val value = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (value.isBlank()) Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                            else { textInput = value; previewCandidates = emptyList() }
                        }) { Icon(Icons.Rounded.ContentPaste, contentDescription = "粘贴") }
                        IconButton(enabled = !isParsing && !isSaving, onClick = {
                            titleInput = ""; textInput = ""; previewCandidates = emptyList(); statusMessage = null
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "清空")
                        }
                    }
                }
            )
            Button(
                onClick = {
                    scope.launch {
                        parseText(context, container, titleInput, textInput,
                            onParsing = { isParsing = it },
                            onStatus = { statusMessage = it },
                            onCandidates = { previewCandidates = it })
                    }
                },
                enabled = !isParsing && !isSaving && textInput.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isParsing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("立即本地识别")
            }
            statusMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            previewCandidates.forEachIndexed { index, candidate ->
                val task = candidate.task
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (previewCandidates.size > 1) "识别任务 ${index + 1}" else "识别结果预览",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(
                                enabled = !isSaving,
                                onClick = {
                                    previewCandidates = previewCandidates.toMutableList().also { it.removeAt(index) }
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "移除此条", modifier = Modifier.size(16.dp))
                            }
                        }
                        OutlinedTextField(
                            value = task.courseName,
                            enabled = !isSaving,
                            singleLine = true,
                            onValueChange = { updated ->
                                previewCandidates = previewCandidates.toMutableList().also { list ->
                                    list[index] = candidate.copy(task = task.copy(courseName = updated))
                                }
                            },
                            label = { Text("课程名") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = task.title,
                            enabled = !isSaving,
                            singleLine = true,
                            onValueChange = { updated ->
                                previewCandidates = previewCandidates.toMutableList().also { list ->
                                    list[index] = candidate.copy(task = task.copy(title = updated))
                                }
                            },
                            label = { Text("任务标题") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        AssistChip(
                            enabled = !isSaving,
                            onClick = {
                                val cal = Calendar.getInstance().apply { timeInMillis = task.deadlineEpochMillis }
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        TimePickerDialog(
                                            context,
                                            { _, h, min ->
                                                val picked = Calendar.getInstance().apply { set(y, m, d, h, min, 0) }
                                                previewCandidates = previewCandidates.toMutableList().also { list ->
                                                    list[index] = candidate.copy(
                                                        task = task.copy(
                                                            deadlineEpochMillis = picked.timeInMillis,
                                                            isDeadlineConfirmed = true
                                                        )
                                                    )
                                                }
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
                            leadingIcon = {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("截止：${CountdownFormatter.formatDeadlineFull(task.deadlineEpochMillis)}") }
                        )
                    }
                }
            }
            if (previewCandidates.isNotEmpty()) {
                Button(
                    enabled = !isSaving && previewCandidates.all { it.task.title.isNotBlank() },
                    onClick = {
                        isSaving = true
                        scope.launch {
                            try {
                                val saved = previewCandidates.map { candidate ->
                                    container.taskRepository.upsertCapturedTask(candidate.task, candidate.isExtensionUpdate).first
                                }
                                previewCandidates = emptyList()
                                Toast.makeText(context, "已保存 ${saved.size} 条 DDL 到看板", Toast.LENGTH_SHORT).show()
                                if (saved.size == 1) onSavedAndOpenTask(saved.first()) else onBatchSavedGoDashboard()
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                statusMessage = "保存失败：${error.message}"
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (previewCandidates.size > 1) "批量保存全部 ${previewCandidates.size} 条任务" else "保存识别结果")
                }
            }
        }
    }
}

private suspend fun parseText(
    context: Context,
    container: AppContainer,
    title: String,
    text: String,
    onParsing: (Boolean) -> Unit,
    onStatus: (String) -> Unit,
    onCandidates: (List<ParsedTaskCandidate>) -> Unit
) {
    if (text.isBlank()) {
        Toast.makeText(context, "请先粘贴文本", Toast.LENGTH_SHORT).show()
        return
    }
    onParsing(true)
    onCandidates(emptyList())
    try {
        val outcome = container.extractionPipeline.extract(
        message = IncomingMessage(title = title.trim(), content = text.trim(), isManualInput = true),
        platforms = container.platformRepository.getAll(),
        settings = container.settingsRepository.getSettingsSnapshot()
    )
    when (outcome) {
        is ExtractionOutcome.Success -> {
            onCandidates(outcome.candidates)
            onStatus("识别到 ${outcome.candidates.size} 条任务，请检查后保存。")
        }
        is ExtractionOutcome.RejectedByNoise -> onStatus(outcome.reason)
        is ExtractionOutcome.Failed -> {
            onCandidates(outcome.fallbackCandidates)
            onStatus(outcome.reason)
        }
    }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        onStatus("识别失败：${error.message}")
    } finally {
        onParsing(false)
    }
}
