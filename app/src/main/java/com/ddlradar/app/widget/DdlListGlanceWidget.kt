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
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.ddlradar.app.DdlRadarApplication
import com.ddlradar.app.MainActivity
import com.ddlradar.app.R
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.ui.common.CountdownFormatter

val WIDGET_TASK_ID_KEY = ActionParameters.Key<Long>("widget_task_id")

class DdlListWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DdlListGlanceWidget()
}

class RefreshWidgetsActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        WidgetRefresher.refreshAll(context)
    }
}

class CompleteTaskActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val taskId = parameters[WIDGET_TASK_ID_KEY] ?: return
        val app = context.applicationContext as? DdlRadarApplication ?: return
        app.container.taskRepository.markCompleted(taskId)
    }
}

class DdlListGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? DdlRadarApplication
        val tasks = app?.container?.taskRepository?.getActiveTasksSync()?.take(4).orEmpty()
        val now = System.currentTimeMillis()

        provideContent {
            GlanceTheme {
                WidgetListContent(context = context, tasks = tasks, nowMillis = now)
            }
        }
    }

    @Composable
    private fun WidgetListContent(
        context: Context,
        tasks: List<DdlTaskEntity>,
        nowMillis: Long
    ) {
        val openHomeIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(ColorProvider(R.color.widget_bg))
                .padding(14.dp)
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "拾刻 · 近期截止",
                    style = TextStyle(
                        color = ColorProvider(R.color.widget_text_primary),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity(openHomeIntent))
                )
                Text(
                    text = "刷新",
                    style = TextStyle(
                        color = ColorProvider(R.color.widget_accent),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = GlanceModifier
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .clickable(actionRunCallback<RefreshWidgetsActionCallback>())
                )
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            if (tasks.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(actionStartActivity(openHomeIntent)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "当前暂无待办 DDL，继续保持！",
                        style = TextStyle(
                            color = ColorProvider(R.color.widget_text_secondary),
                            fontSize = 13.sp
                        )
                    )
                }
            } else {
                tasks.forEach { task ->
                    val urgency = CountdownFormatter.urgencyLevel(task.deadlineEpochMillis, nowMillis)
                    val openTaskIntent = Intent(context, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_OPEN_TASK_ID, task.id)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }

                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .cornerRadius(12.dp)
                            .background(ColorProvider(R.color.widget_card_bg))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .width(4.dp)
                                .height(28.dp)
                                .cornerRadius(2.dp)
                                .background(ColorProvider(urgency.color))
                        ) {}
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Column(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .clickable(actionStartActivity(openTaskIntent))
                        ) {
                            Text(
                                text = "${task.courseName} · ${task.title}",
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(R.color.widget_text_primary),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                            Text(
                                text = "${task.sourcePlatformName} · ${CountdownFormatter.formatDeadlineShort(task.deadlineEpochMillis)}",
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(R.color.widget_text_secondary),
                                    fontSize = 11.sp
                                )
                            )
                        }
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = CountdownFormatter.formatRemainingShort(task.deadlineEpochMillis, nowMillis),
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(urgency.color),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = GlanceModifier.clickable(actionStartActivity(openTaskIntent))
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(8.dp)
                                .background(ColorProvider(R.color.widget_done_bg))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                .clickable(
                                    actionRunCallback<CompleteTaskActionCallback>(
                                        actionParametersOf(WIDGET_TASK_ID_KEY to task.id)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✓",
                                style = TextStyle(
                                    color = ColorProvider(R.color.widget_done_text),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
