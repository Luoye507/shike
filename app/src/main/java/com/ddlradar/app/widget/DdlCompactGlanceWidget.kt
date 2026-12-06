package com.ddlradar.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.ddlradar.app.DdlRadarApplication
import com.ddlradar.app.MainActivity
import com.ddlradar.app.R
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.ui.common.CountdownFormatter

class DdlCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DdlCompactGlanceWidget()
}

class DdlCompactGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? DdlRadarApplication
        val nextTask = app?.container?.taskRepository?.getActiveTasksSync()?.firstOrNull()
        val now = System.currentTimeMillis()

        provideContent {
            GlanceTheme {
                CompactWidgetContent(context = context, task = nextTask, nowMillis = now)
            }
        }
    }

    @Composable
    private fun CompactWidgetContent(
        context: Context,
        task: DdlTaskEntity?,
        nowMillis: Long
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            if (task != null) putExtra(MainActivity.EXTRA_OPEN_TASK_ID, task.id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        if (task == null) {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(20.dp)
                    .background(ColorProvider(R.color.widget_empty_bg))
                    .padding(14.dp)
                    .clickable(actionStartActivity(intent)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "拾刻",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFF93C5FD)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                Text(
                    text = "全部清空",
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            return
        }

        val urgency = CountdownFormatter.urgencyLevel(task.deadlineEpochMillis, nowMillis)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(ColorProvider(urgency.color))
                .padding(14.dp)
                .clickable(actionStartActivity(intent))
        ) {
            Text(
                text = "${task.courseName} · ${task.sourcePlatformName}",
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color(0xFFE2E8F0)),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Column {
                Text(
                    text = CountdownFormatter.formatRemainingShort(task.deadlineEpochMillis, nowMillis),
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = task.title,
                    maxLines = 2,
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFF8FAFC)),
                        fontSize = 12.sp
                    )
                )
            }
            Spacer(modifier = GlanceModifier.defaultWeight())
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = CountdownFormatter.formatDeadlineShort(task.deadlineEpochMillis),
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFFEF08A)),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = GlanceModifier.defaultWeight()
                )
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(ColorProvider(Color(0x33FFFFFF)))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                        .clickable(
                            actionRunCallback<CompleteTaskActionCallback>(
                                actionParametersOf(WIDGET_TASK_ID_KEY to task.id)
                            )
                        )
                ) {
                    Text(
                        text = "✓ 完成",
                        style = TextStyle(
                            color = ColorProvider(Color.White),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}
