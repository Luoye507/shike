package com.ddlradar.app.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ddlradar.app.DdlRadarApplication
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object DailyDigestScheduler {
    private const val WORK_NAME = "shike_daily_digest"
    private const val PREFS = "shike_daily_digest_state"
    private const val KEY_LAST_POSTED_DATE = "last_posted_date"

    /** 计算距离下一次 [hour]:00 的毫秒数（严格大于当前时刻）。 */
    fun initialDelayMillis(nowMillis: Long, hour: Int, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        val now = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zoneId)
        var next = now.withHour(hour.coerceIn(0, 23)).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return next.toInstant().toEpochMilli() - nowMillis
    }

    fun apply(context: Context, enabled: Boolean, hour: Int) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<DailyDigestWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMillis(System.currentTimeMillis(), hour), TimeUnit.MILLISECONDS)
            .addTag("digest_hour_$hour")
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }

    internal fun markPostedToday(context: Context, today: LocalDate) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_POSTED_DATE, today.toString()).apply()
    }

    internal fun alreadyPostedToday(context: Context, today: LocalDate): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_POSTED_DATE, null) == today.toString()

    /** 立即生成并发送一次早报（用于设置页预览），返回是否有内容可发。 */
    suspend fun postNow(context: Context, force: Boolean): Boolean {
        val app = context.applicationContext as? DdlRadarApplication ?: return false
        val container = app.container
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        if (!force && alreadyPostedToday(context, today)) return false
        val digest = DailyDigestBuilder.build(container.taskRepository.getActiveTasksSync(), now, zone)
            ?: return false
        container.notificationHelper.showDailyDigest(digest)
        if (!force) markPostedToday(context, today)
        return true
    }
}

class DailyDigestWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DdlRadarApplication ?: return Result.success()
        val settings = runCatching { app.container.settingsRepository.getSettingsSnapshot() }.getOrNull()
            ?: return Result.success()
        if (!settings.dailyDigestEnabled) return Result.success()
        runCatching { DailyDigestScheduler.postNow(applicationContext, force = false) }
        return Result.success()
    }
}
