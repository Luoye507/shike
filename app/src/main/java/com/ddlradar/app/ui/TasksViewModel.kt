package com.ddlradar.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.prefs.AppSettings
import com.ddlradar.app.data.prefs.SettingsRepository
import com.ddlradar.app.data.repository.PlatformRepository
import com.ddlradar.app.data.repository.TaskRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class TaskState(
    val tasks: List<DdlTaskEntity>,
    val platforms: List<PlatformConfigEntity>,
    val settings: AppSettings
) {
    val review = tasks.filter { it.status == TaskStatus.NEEDS_REVIEW }
    val enabled = platforms.filter { it.isEnabled }
    val platformById = platforms.associateBy { it.id }
}

internal class TasksViewModel(
    private val repository: TaskRepository,
    platforms: PlatformRepository,
    private val settings: SettingsRepository
) : ViewModel() {
    var guideDismissed = false
    val state = combine(
        repository.observeAllTasks(), platforms.observeAll(), settings.settingsFlow, ::TaskState
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val logs = repository.observeRecentLogs()
    private val notices = Channel<String>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()

    private fun applyChange(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                notices.send("操作失败 · ${failure.localizedMessage}")
            }
        }
    }

    fun toggle(task: DdlTaskEntity) = applyChange {
        if (task.status == TaskStatus.COMPLETED) repository.reopenTask(task.id)
        else repository.markCompleted(task.id)
    }

    fun archive() = applyChange {
        notices.send("已归档 ${repository.completeOverdueTasks()} 项逾期任务")
    }

    fun clearCompleted() = applyChange {
        notices.send("已清空 ${repository.clearCompletedTasks()} 项任务")
    }

    fun confirm(ids: List<Long>) = applyChange { repository.confirmReviewTasks(ids) }
    fun dismiss(id: Long) = applyChange { repository.dismissTask(id) }
    fun clearLogs() = applyChange { repository.clearRawLogs() }
    fun finishGuide() = applyChange { settings.setNotificationGuideCompleted(true) }
}
