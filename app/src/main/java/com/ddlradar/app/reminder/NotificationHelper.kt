package com.ddlradar.app.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ddlradar.app.MainActivity
import com.ddlradar.app.R
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.service.DdlNotificationListenerService
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_STANDARD = "ddl_standard_reminders"
        const val CHANNEL_URGENT = "ddl_urgent_alarms"
        const val CHANNEL_CAPTURE = "ddl_auto_capture"
        const val CHANNEL_DIGEST = "ddl_daily_digest"
        private const val DIGEST_NOTIFICATION_ID = 95001

        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_IS_STRONG = "extra_is_strong"
    }

    private val timeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
        .withZone(ZoneId.systemDefault())

    fun ensureChannelsCreated() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val standard = NotificationChannel(
            CHANNEL_STANDARD,
            context.getString(R.string.channel_standard_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_standard_desc)
            enableVibration(true)
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val urgent = NotificationChannel(
            CHANNEL_URGENT,
            context.getString(R.string.channel_urgent_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_urgent_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 700)
            setBypassDnd(true)
            setSound(
                alarmSound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val capture = NotificationChannel(
            CHANNEL_CAPTURE,
            context.getString(R.string.channel_capture_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_capture_desc)
        }

        val digest = NotificationChannel(
            CHANNEL_DIGEST,
            context.getString(R.string.channel_digest_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_digest_desc)
        }

        manager.createNotificationChannels(listOf(standard, urgent, capture, digest))
    }

    fun showDailyDigest(digest: DailyDigest) {
        if (!PermissionHelper.isPostNotificationsGranted(context)) return
        ensureChannelsCreated()

        val openApp = PendingIntent.getActivity(
            context,
            DIGEST_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val inbox = NotificationCompat.InboxStyle()
            .setBigContentTitle("拾刻早报 · ${digest.title}")
            .setSummaryText(digest.summary)
        digest.lines.forEach { inbox.addLine(it) }

        val notification = NotificationCompat.Builder(context, CHANNEL_DIGEST)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("拾刻早报 · ${digest.title}")
            .setContentText(digest.summary)
            .setStyle(inbox)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(DIGEST_NOTIFICATION_ID, notification)
        }
    }

    fun showStandardReminder(task: DdlTaskEntity, remainingText: String) {
        if (!PermissionHelper.isPostNotificationsGranted(context)) return
        ensureChannelsCreated()

        val openDetail = openTaskDetailPendingIntent(task.id)
        val jumpAction = jumpTaskPendingIntent(task.id)
        val doneAction = actionBroadcastPendingIntent(
            ReminderAlarmReceiver.ACTION_MARK_DONE,
            task.id,
            20000 + task.id.toInt()
        )

        val deadlineStr = timeFormatter.format(Instant.ofEpochMilli(task.deadlineEpochMillis))
        val content = buildString {
            append("截止：$deadlineStr（$remainingText）")
            if (task.locationOrPlatform.isNotBlank()) append(" · ${task.locationOrPlatform}")
            if (task.submissionRequirement.isNotBlank()) append("\n要求：${task.submissionRequirement}")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_STANDARD)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("【${task.courseName}】${task.title}")
            .setContentText("截止：$deadlineStr（$remainingText）")
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openDetail)
            .addAction(0, "一键直达", jumpAction)
            .addAction(0, "标记完成", doneAction)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(30000 + task.id.toInt(), notification)
        }
    }

    fun showUrgentFullScreenReminder(task: DdlTaskEntity, remainingText: String) {
        if (!PermissionHelper.isPostNotificationsGranted(context)) return
        ensureChannelsCreated()

        val fullScreenIntent = Intent(context, UrgentReminderActivity::class.java).apply {
            putExtra(EXTRA_TASK_ID, task.id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            40000 + task.id.toInt(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val doneAction = actionBroadcastPendingIntent(
            ReminderAlarmReceiver.ACTION_MARK_DONE,
            task.id,
            50000 + task.id.toInt()
        )
        val snoozeAction = actionBroadcastPendingIntent(
            ReminderAlarmReceiver.ACTION_SNOOZE_15M,
            task.id,
            60000 + task.id.toInt()
        )
        val jumpAction = jumpTaskPendingIntent(task.id)

        val deadlineStr = timeFormatter.format(Instant.ofEpochMilli(task.deadlineEpochMillis))
        val notification = NotificationCompat.Builder(context, CHANNEL_URGENT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("临期强提醒：${task.courseName} · ${task.title}")
            .setContentText("$remainingText 截止（$deadlineStr）")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setOngoing(true)
            .addAction(0, "一键直达", jumpAction)
            .addAction(0, "15分钟后再响", snoozeAction)
            .addAction(0, "已完成", doneAction)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(70000 + task.id.toInt(), notification)
        }
    }

    fun showAutoCapturedNotification(task: DdlTaskEntity, isUpdated: Boolean) {
        if (!PermissionHelper.isPostNotificationsGranted(context)) return
        ensureChannelsCreated()

        val deadlineStr = timeFormatter.format(Instant.ofEpochMilli(task.deadlineEpochMillis))
        val prefix = if (isUpdated) "已更新 DDL" else "已自动捕获新 DDL"
        val notification = NotificationCompat.Builder(context, CHANNEL_CAPTURE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$prefix：${task.courseName}")
            .setContentText("${task.title} · 截止 $deadlineStr（${task.sourcePlatformName}）")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openTaskDetailPendingIntent(task.id))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(80000 + task.id.toInt(), notification)
        }
    }

    fun cancelTaskNotifications(taskId: Long) {
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(30000 + taskId.toInt())
        nm.cancel(70000 + taskId.toInt())
    }

    fun cancelUrgentNotification(taskId: Long) {
        NotificationManagerCompat.from(context).cancel(70000 + taskId.toInt())
    }

    private fun jumpTaskPendingIntent(taskId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_JUMP_TASK_ID, taskId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            10000 + taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openTaskDetailPendingIntent(taskId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_TASK_ID, taskId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            90000 + taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionBroadcastPendingIntent(action: String, taskId: Long, reqCode: Int): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

object PermissionHelper {

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            .orEmpty()
        val expected = ComponentName(context, DdlNotificationListenerService::class.java).flattenToString()
        val shortExpected = ComponentName(context, DdlNotificationListenerService::class.java).flattenToShortString()
        return flat.split(':').any { it.equals(expected, true) || it.equals(shortExpected, true) }
    }

    fun isPostNotificationsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun notificationListenerSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appNotificationSettingsIntent(context: Context): Intent =
        otherAppNotificationSettingsIntent(context.packageName)

    fun otherAppNotificationSettingsIntent(packageName: String): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun isAppInstalled(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    fun openAppNotificationSettings(
        context: Context,
        packageName: String,
        appName: String
    ): Boolean {
        if (packageName.isBlank()) {
            android.widget.Toast.makeText(context, "该平台尚未填写应用包名", android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        if (!isAppInstalled(context, packageName)) {
            android.widget.Toast.makeText(context, "本机未安装「$appName」($packageName)", android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        val opened = runCatching {
            context.startActivity(otherAppNotificationSettingsIntent(packageName))
        }.isSuccess
        if (opened) return true

        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(fallback) }.isSuccess
    }

    fun exactAlarmSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            appNotificationSettingsIntent(context)
        }

    fun fullScreenIntentSettings(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            appNotificationSettingsIntent(context)
        }

    fun batteryOptimizationIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
