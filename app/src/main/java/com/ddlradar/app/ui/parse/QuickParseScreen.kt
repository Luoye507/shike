package com.ddlradar.app.ui.parse

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ddlradar.app.ui.common.*

private val examples = listOf(
    "单条作业" to "【数据结构】实验报告明晚 23:59 前提交至学习通，上传 PDF。",
    "群公告" to "1. 操作系统实验报告，本周五22:00前在雨课堂提交\n2. 概率论第6章习题，下周一上课前交纸质版",
    "延期" to "【高等数学】期中复习作业截止时间延期至后天23:59。"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickParseScreen(model: ParseEditor, back: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val preview = model.items.isNotEmpty()
    var discard by remember { mutableStateOf(false) }
    val leave = { if (!model.busy) { if (preview) discard = true else back() } }
    BackHandler { leave() }
    LaunchedEffect(model.saved) {
        model.saved?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            onSaved()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (preview) "核对任务 · ${model.items.size}" else "粘贴识别") },
                navigationIcon = { ActionIcon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", leave) },
                actions = {
                    if (preview) TextButton(onClick = { model.input(model.text) }) { Text("修改原文") }
                }
            )
        },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().imePadding().padding(16.dp)) {
                model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                ActionButton(
                    when {
                        model.busy -> "正在处理…"
                        preview -> "确认保存 ${model.items.size} 项"
                        else -> "识别任务"
                    },
                    enabled = !model.busy && (model.text.isNotBlank() || model.subject.isNotBlank()) &&
                        model.items.all { it.task.title.isNotBlank() }
                ) { if (preview) model.save() else model.parse() }
            }
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!preview) item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    model.hint?.let { Text(it) }
                    OutlinedTextField(model.text, { model.input(it) }, Modifier.fillMaxWidth(),
                        enabled = !model.busy, minLines = 5, maxLines = 10, shape = RoundedCornerShape(16.dp),
                        label = { Text("通知或群公告") }, placeholder = { Text("例如 明晚八点前交实验报告") },
                        trailingIcon = {
                            if (model.text.isEmpty()) ActionIcon(Icons.Rounded.ContentPaste, "粘贴") {
                                val text = clipboard.getText()?.text
                                if (text.isNullOrBlank()) Toast.makeText(context, "剪贴板没有文字", Toast.LENGTH_SHORT).show()
                                else model.input(text)
                            } else ActionIcon(Icons.Rounded.Close, "清空") { model.input("", "") }
                        })
                    OutlinedTextField(model.subject, { model.input(model.text, it) }, Modifier.fillMaxWidth(),
                        enabled = !model.busy, label = { Text("来源标题或群名（选填）") }, singleLine = true)
                    Text("仅在本机识别，支持多条编号公告", style = MaterialTheme.typography.bodyMedium)
                    if (model.text.isBlank()) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        examples.forEach { (label, text) ->
                            AssistChip({ model.input(text, ""); model.parse() }, { Text("$label 示例") })
                        }
                    }
                }
            }
            itemsIndexed(model.items) { index, item ->
                val task = item.task
                Surface(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (item.isExtensionUpdate) "延期通知" else "任务 ${index + 1}",
                                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            ActionIcon(Icons.Rounded.Close, "移除此项") { model.edit(index, null) }
                        }
                        OutlinedTextField(task.title, { model.edit(index, task.copy(title = it)) },
                            Modifier.fillMaxWidth(), label = { Text("任务标题") }, singleLine = true)
                        OutlinedTextField(task.courseName, { model.edit(index, task.copy(courseName = it)) },
                            Modifier.fillMaxWidth(), label = { Text("课程") }, singleLine = true)
                        if (!task.isDeadlineConfirmed) Text("时间由系统推测，请核对", color = MaterialTheme.colorScheme.error)
                        DeadlineField(task.deadlineEpochMillis, task.isDeadlineConfirmed, !model.busy) {
                            model.edit(index, task.copy(deadlineEpochMillis = it, isDeadlineConfirmed = true))
                        }
                    }
                }
            }
        }
    }
    if (discard) ConfirmAction("退出识别？", "核对中的任务还未保存。", "退出", { discard = false }, back)
}
