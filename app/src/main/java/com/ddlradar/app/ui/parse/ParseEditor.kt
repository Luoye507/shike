package com.ddlradar.app.ui.parse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.RawNotificationLogEntity
import com.ddlradar.app.parser.ExtractionOutcome
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.parser.ParsedTaskCandidate
import com.ddlradar.app.service.TaskCapture
import com.ddlradar.app.ui.common.FormViewModel
import com.ddlradar.app.ui.detail.prepareForSave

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

internal class ParseEditor(
    private val capture: TaskCapture,
    initial: ParseShareState,
    private val log: RawNotificationLogEntity?
) : FormViewModel() {
    var subject by mutableStateOf(log?.title ?: initial.subject)
        private set
    var text by mutableStateOf(log?.content ?: initial.text)
        private set
    val hint = initial.imageHint
    var items by mutableStateOf(emptyList<ParsedTaskCandidate>())
        private set

    init {
        if (log != null || initial.shouldParse) parse()
    }

    fun input(body: String, title: String = subject) {
        if (busy) return
        subject = title
        text = body
        items = emptyList()
        error = null
    }

    fun parse() = submit {
        val message = if (log != null) IncomingMessage(
            packageName = log.packageName, appLabel = log.appLabel,
            postedAtMillis = log.postedAtMillis, notificationKey = log.notificationKey,
            title = subject.trim(), content = text.trim(), isManualInput = true
        ) else IncomingMessage(title = subject.trim(), content = text.trim(), isManualInput = true)
        when (val result = capture.preview(message)) {
            is ExtractionOutcome.Success -> items = result.candidates
            is ExtractionOutcome.RejectedByNoise -> error = result.reason
            is ExtractionOutcome.Failed -> {
                error = result.reason
                items = result.fallbackCandidates
            }
        }
    }

    fun edit(index: Int, task: DdlTaskEntity?) {
        if (busy) return
        items = items.toMutableList().apply {
            if (task == null) removeAt(index) else set(index, get(index).copy(task = task))
        }
    }

    fun save() = submit {
        val ready = items.map { it.copy(task = it.task.prepareForSave()) }
        saved = capture.save(ready, log?.id).summary
    }
}
