package com.ddlradar.app.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ddlradar.app.data.prefs.AppSettings
import com.ddlradar.app.data.prefs.ReminderSettings
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.ui.common.CountdownFormatter
import com.ddlradar.app.ui.common.ExpandableSection
import kotlinx.coroutines.launch

@Composable
internal fun ReminderOptions(container: AppContainer, settings: AppSettings) {
    val scope = rememberCoroutineScope()
    val reminder = settings.reminderSettings
    fun save(next: ReminderSettings) {
        scope.launch {
            container.settingsRepository.saveReminderSettings(next)
            if (next.notifyOnAutoCapture == reminder.notifyOnAutoCapture) {
                container.reminderScheduler.rebuildAllActiveTaskAlarms()
            }
        }
    }

    ExpandableSection("任务提醒", "提醒时间、强提醒和点击直达", Icons.Rounded.Alarm) {
        SwitchRow("临期全屏强提醒", reminder.globalStrongReminderEnabled) {
            save(reminder.copy(globalStrongReminderEnabled = it))
        }
        SwitchRow("捕获任务时静默通知", reminder.notifyOnAutoCapture) {
            save(reminder.copy(notifyOnAutoCapture = it))
        }
        SwitchRow("点击任务直接打开作业页", settings.tapCardDirectJump) {
            scope.launch { container.settingsRepository.setTapCardDirectJump(it) }
        }
        Text("提前提醒（至少保留一项）", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
            val offsets = reminder.defaultOffsetsMinutes
            listOf(2880, 1440, 720, 360, 120, 60, 30).forEach { offset ->
                val selected = offset in offsets
                FilterChip(selected, {
                    val next = if (selected) offsets - offset else (offsets + offset).sortedDescending()
                    save(reminder.copy(defaultOffsetsMinutes = next))
                }, { Text(CountdownFormatter.formatOffsetLabel(offset).removePrefix("提前 ")) },
                    enabled = !selected || offsets.size > 1)
            }
        }
        if (reminder.globalStrongReminderEnabled) {
            Text("距截止多久改用强提醒", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                listOf(30, 60, 120, 360).forEach { threshold ->
                    FilterChip(reminder.strongReminderThresholdMinutes == threshold,
                        { save(reminder.copy(strongReminderThresholdMinutes = threshold)) },
                        { Text(CountdownFormatter.formatOffsetLabel(threshold).removePrefix("提前 ")) })
                }
            }
        }
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, change)
    }
}
