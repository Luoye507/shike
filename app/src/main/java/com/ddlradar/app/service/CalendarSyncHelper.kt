package com.ddlradar.app.service

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.ui.common.CountdownFormatter

object CalendarSyncHelper {

    fun syncTaskToSystemCalendar(context: Context, task: DdlTaskEntity): Boolean {
        val endMillis = task.deadlineEpochMillis
        val startMillis = (endMillis - 30 * 60_000L).coerceAtLeast(System.currentTimeMillis())
        val description = buildString {
            appendLine("来源平台：${task.sourcePlatformName}（${task.sourcePlatformType.label}）")
            appendLine("任务类型：${task.taskType.label}")
            appendLine("截止时间：${CountdownFormatter.formatDeadlineFull(task.deadlineEpochMillis)}")
            if (task.submissionRequirement.isNotBlank()) {
                appendLine("提交要求：${task.submissionRequirement}")
            }
            if (task.sourceUrl.isNotBlank()) {
                appendLine("直达链接：${task.sourceUrl}")
            }
            append("—— 由「拾刻」一键同步")
        }

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.Events.TITLE, "[DDL] 【${task.courseName}】${task.title}")
            putExtra(
                CalendarContract.Events.EVENT_LOCATION,
                task.locationOrPlatform.ifBlank { task.sourcePlatformName }
            )
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val opened = runCatching { context.startActivity(intent) }.isSuccess
        if (!opened) {
            Toast.makeText(context, "未找到可用的系统日历应用", Toast.LENGTH_SHORT).show()
        }
        return opened
    }
}
