package com.ddlradar.app.reminder

import android.app.KeyguardManager
import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ddlradar.app.DdlRadarApplication
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.service.SourceJumpRouter
import com.ddlradar.app.ui.common.CountdownFormatter
import com.ddlradar.app.ui.theme.DdlRadarTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class UrgentReminderActivity : ComponentActivity() {

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenDisplay()

        val taskId = intent.getLongExtra(NotificationHelper.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) {
            finish()
            return
        }

        val container = (applicationContext as DdlRadarApplication).container
        // Cancel the notification audio before starting Activity ringtone so sounds never overlap
        container.notificationHelper.cancelUrgentNotification(taskId)
        startAlarmFeedback()

        setContent {
            DdlRadarTheme {
                val scope = rememberCoroutineScope()
                var task by remember { mutableStateOf<DdlTaskEntity?>(null) }
                var platform by remember { mutableStateOf<PlatformConfigEntity?>(null) }
                var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }

                LaunchedEffect(taskId) {
                    val loaded = container.taskRepository.getTaskById(taskId)
                    if (loaded == null) {
                        stopAlarmFeedback()
                        finish()
                    } else {
                        task = loaded
                        platform = loaded.platformId?.let { container.platformRepository.getById(it) }
                    }
                }

                LaunchedEffect(Unit) {
                    while (true) {
                        delay(1000L)
                        nowMillis = System.currentTimeMillis()
                    }
                }

                val currentTask = task
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF991B1B), Color(0xFFDC2626), Color(0xFF7F1D1D))
                                )
                            )
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(60.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "DDL 临期强提醒",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            if (currentTask != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = CountdownFormatter.formatDetailedCountdown(
                                        currentTask.deadlineEpochMillis,
                                        nowMillis
                                    ),
                                    style = MaterialTheme.typography.displaySmall,
                                    color = Color(0xFFFEF08A),
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        if (currentTask != null) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "${currentTask.courseName} · ${currentTask.taskType.label}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFFDC2626),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = currentTask.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color(0xFF0F172A),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "截止时间：${CountdownFormatter.formatDeadlineFull(currentTask.deadlineEpochMillis)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFF334155)
                                    )
                                    Text(
                                        text = "来源平台：${currentTask.sourcePlatformName}（${currentTask.sourcePlatformType.label}）",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFF475569)
                                    )
                                    if (currentTask.locationOrPlatform.isNotBlank()) {
                                        Text(
                                            text = "地点/提交处：${currentTask.locationOrPlatform}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color(0xFF475569)
                                        )
                                    }
                                    if (currentTask.submissionRequirement.isNotBlank()) {
                                        Text(
                                            text = "提交要求：${currentTask.submissionRequirement}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color(0xFF1E293B),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    stopAlarmFeedback()
                                    container.notificationHelper.cancelTaskNotifications(taskId)
                                    currentTask?.let {
                                        SourceJumpRouter.jumpToTask(this@UrgentReminderActivity, it, platform)
                                    }
                                    finish()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFFB91C1C)
                                )
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("一键直达去提交", fontWeight = FontWeight.Bold)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        stopAlarmFeedback()
                                        scope.launch {
                                            container.reminderScheduler.scheduleSnooze(taskId, 15)
                                            finish()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) {
                                    Icon(Icons.Rounded.Snooze, contentDescription = null)
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("15分钟后再响")
                                }

                                Button(
                                    onClick = {
                                        stopAlarmFeedback()
                                        scope.launch {
                                            container.taskRepository.markCompleted(taskId)
                                            finish()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF16A34A),
                                        contentColor = Color.White
                                    )
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("已完成")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        stopAlarmFeedback()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun enableLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun startAlarmFeedback() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        }

        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 400, 600, 800)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private fun stopAlarmFeedback() {
        runCatching { ringtone?.stop() }
        runCatching { vibrator?.cancel() }
        ringtone = null
        vibrator = null
    }
}
