package com.ddlradar.app.ui.common

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun Reveal(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = fadeIn(tween(170)) + scaleIn(tween(180), initialScale = .98f),
        exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = .98f)
    ) { content() }
}

@Composable
internal fun ActionButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, tween(120), label = "press")
    Button(
        onClick = onClick, enabled = enabled, interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).scale(scale),
        shape = RoundedCornerShape(16.dp)
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
internal fun ActionIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .9f else 1f, tween(100), label = "press")
    IconButton(onClick = onClick, interactionSource = interaction) {
        Icon(icon, label, Modifier.scale(scale))
    }
}

@Composable
internal fun ConfirmAction(title: String, detail: String, label: String, close: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = close, title = { Text(title) }, text = { Text(detail) },
        confirmButton = { TextButton(onClick = { close(); confirm() }) { Text(label, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = close) { Text("取消") } }
    )
}

@Composable
internal fun ExpandableSection(title: String, description: String, icon: ImageVector, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val angle by animateFloatAsState(if (expanded) 180f else 0f, tween(180), label = "expand")
    Surface(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.KeyboardArrowDown, if (expanded) "收起" else "展开", Modifier.rotate(angle))
            }
            Reveal(expanded) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
                    content()
                }
            }
        }
    }
}

internal fun endOfDay(days: Long): Long = LocalDate.now().plusDays(days).atTime(23, 59)
    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

@Composable
internal fun DeadlineField(millis: Long, confirmed: Boolean, enabled: Boolean = true, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    val time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    OutlinedButton(
        enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        shape = RoundedCornerShape(14.dp),
        onClick = {
            DatePickerDialog(context, { _, year, month, day ->
                TimePickerDialog(context, { _, hour, minute ->
                    onChange(LocalDate.of(year, month + 1, day).atTime(hour, minute)
                        .atZone(time.zone).toInstant().toEpochMilli())
                }, time.hour, time.minute, true).show()
            }, time.year, time.monthValue - 1, time.dayOfMonth).show()
        }
    ) {
        Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text((if (confirmed) "截止 " else "推测 ") + CountdownFormatter.formatDeadlineFull(millis))
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        listOf(0L to "今晚", 1L to "明晚", 2L to "后天", 7L to "一周后").forEach { (day, label) ->
            AssistChip(onClick = { onChange(endOfDay(day)) }, label = { Text("$label 23:59") }, enabled = enabled)
        }
        listOf(1L, 3L).forEach { days ->
            AssistChip(onClick = { onChange(time.plusDays(days).toInstant().toEpochMilli()) },
                label = { Text("延后 $days 天") }, enabled = enabled)
        }
    }
}

@Composable
internal fun LiveCountdown(deadline: Long) {
    val now by produceState(System.currentTimeMillis(), deadline) {
        while (true) {
            value = System.currentTimeMillis()
            delay(CountdownFormatter.nextRefreshDelayMillis(deadline, value) ?: break)
        }
    }
    Text(CountdownFormatter.formatLiveCountdown(deadline, now),
        color = if (deadline <= now) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleMedium)
}
