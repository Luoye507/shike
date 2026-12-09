package com.ddlradar.app.ui.parse

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlashOn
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.parser.ExtractionOutcome
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.parser.ParsedTaskCandidate
import com.ddlradar.app.ui.common.CountdownFormatter
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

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

    Scaffold(topBar = { TopAppBar(title = { Text("本地识别", fontWeight = FontWeight.Bold) }) }) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            imageHint?.let { message ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Text(message, modifier = Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it; previewCandidates = emptyList() },
                enabled = !isParsing && !isSaving,
                label = { Text("标题（选填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it; previewCandidates = emptyList() },
                enabled = !isParsing && !isSaving,
                label = { Text("粘贴通知或作业文本") },
                minLines = 5,
                maxLines = 9,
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
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isParsing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("本地识别")
            }
            statusMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

            previewCandidates.forEachIndexed { index, candidate ->
                val task = candidate.task
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (previewCandidates.size > 1) "任务 ${index + 1}" else "识别结果", fontWeight = FontWeight.Bold)
                        Text("${task.courseName} · ${task.title}", style = MaterialTheme.typography.titleMedium)
                        Text(CountdownFormatter.formatDeadlineFull(task.deadlineEpochMillis), style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(
                            value = task.title,
                            enabled = !isSaving,
                            onValueChange = { updated -> previewCandidates = previewCandidates.toMutableList().also { list -> list[index] = candidate.copy(task = task.copy(title = updated)) } },
                            label = { Text("编辑任务标题") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            if (previewCandidates.isNotEmpty()) {
                OutlinedButton(
                    enabled = !isSaving && previewCandidates.all { it.task.title.isNotBlank() },
                    onClick = {
                        isSaving = true
                        scope.launch {
                            try {
                                val saved = previewCandidates.map { candidate ->
                                    container.taskRepository.upsertCapturedTask(candidate.task, candidate.isExtensionUpdate).first
                                }
                                previewCandidates = emptyList()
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
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("保存识别结果")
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
