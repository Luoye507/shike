package com.ddlradar.app.ui.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.repository.TaskRepository
import com.ddlradar.app.parser.withCaptureFingerprint
import com.ddlradar.app.ui.common.FormViewModel

internal fun DdlTaskEntity.bindPlatform(platform: PlatformConfigEntity?): DdlTaskEntity {
    if (platformId == platform?.id) return this
    return copy(
        platformId = platform?.id,
        sourcePlatformName = platform?.name ?: "手动录入",
        sourcePlatformType = platform?.type ?: PlatformType.NATIVE_APP,
        sourcePackageName = platform?.effectiveHostPackage().orEmpty(),
        sourceMiniProgramHost = platform?.hostApp ?: MiniProgramHost.NONE,
        sourceNotificationKey = "",
        sourceChatName = "",
        sourceUrl = ""
    )
}

internal fun DdlTaskEntity.prepareForSave(): DdlTaskEntity {
    require(title.isNotBlank()) { "请填写任务标题" }
    val clean = copy(
        title = title.trim(), courseName = courseName.trim(),
        locationOrPlatform = locationOrPlatform.trim(), submissionRequirement = submissionRequirement.trim(),
        sourceUrl = sourceUrl.trim(), sourceChatName = sourceChatName.trim(),
        isDeadlineConfirmed = true,
        status = if (status == TaskStatus.NEEDS_REVIEW) TaskStatus.PENDING else status
    )
    return if (dedupFingerprint.isEmpty()) clean else clean.withCaptureFingerprint()
}

internal class TaskEditor(
    private val tasks: TaskRepository,
    private val original: DdlTaskEntity
) : FormViewModel() {
    var draft by mutableStateOf(original)
        private set
    val dirty get() = draft != original
    val alarms = tasks.observeAlarmsForTask(original.id)

    fun edit(next: DdlTaskEntity) {
        if (!busy) draft = next
    }

    fun save(toggle: Boolean = false) = submit {
        val clean = draft.prepareForSave()
        val next = when {
            !toggle -> clean
            clean.status == TaskStatus.COMPLETED -> clean.copy(status = TaskStatus.PENDING)
            else -> clean.copy(status = TaskStatus.COMPLETED)
        }
        tasks.saveEdit(original, next)
        saved = if (original.id == 0L) "已添加任务" else "已保存修改"
    }

    fun delete() = submit {
        tasks.deleteTask(original.id)
        saved = "已删除任务"
    }
}
