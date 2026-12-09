package com.ddlradar.app.ui.common

import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class UrgencyLevel(
    val label: String,
    val color: Color,
    val containerColor: Color,
    val colorInt: Int
) {
    OVERDUE("已逾期", Color(0xFFB91C1C), Color(0xFFFEE2E2), 0xFFB91C1C.toInt()),
    CRITICAL("极紧急", Color(0xFFDC2626), Color(0xFFFEE2E2), 0xFFDC2626.toInt()),
    WARNING("24h 内", Color(0xFFD97706), Color(0xFFFEF3C7), 0xFFD97706.toInt()),
    SOON("3 天内", Color(0xFF2563EB), Color(0xFFDBEAFE), 0xFF2563EB.toInt()),
    NORMAL("较充裕", Color(0xFF059669), Color(0xFFD1FAE5), 0xFF059669.toInt())
}

object CountdownFormatter {

    private const val MINUTE_MILLIS = 60_000L
    private const val HOUR_MILLIS = 3_600_000L

    private val fullFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm (EEE)", Locale.CHINA)
        .withZone(ZoneId.systemDefault())

    private val shortFormatter = DateTimeFormatter.ofPattern("MM月dd日 HH:mm", Locale.CHINA)
        .withZone(ZoneId.systemDefault())

    private val logFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.CHINA)
        .withZone(ZoneId.systemDefault())

    fun urgencyLevel(
        deadlineMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): UrgencyLevel {
        val diff = deadlineMillis - nowMillis
        val hours = diff / 3_600_000.0
        return when {
            diff < 0L -> UrgencyLevel.OVERDUE
            hours <= 6.0 -> UrgencyLevel.CRITICAL
            hours <= 24.0 -> UrgencyLevel.WARNING
            hours <= 72.0 -> UrgencyLevel.SOON
            else -> UrgencyLevel.NORMAL
        }
    }

    fun formatRemainingShort(
        deadlineMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val diff = deadlineMillis - nowMillis
        val absMinutes = abs(diff) / 60_000L
        val days = absMinutes / (24 * 60)
        val hours = (absMinutes % (24 * 60)) / 60
        val mins = absMinutes % 60

        val body = when {
            days > 0 -> "${days}天${hours}小时"
            hours > 0 -> "${hours}小时${mins}分"
            absMinutes > 0 -> "${mins}分钟"
            else -> "不足1分钟"
        }
        return if (diff < 0L) "已逾期 $body" else "剩 $body"
    }

    fun formatDetailedCountdown(
        deadlineMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val diff = deadlineMillis - nowMillis
        val absSeconds = abs(diff) / 1000L
        val days = absSeconds / 86400
        val hours = (absSeconds % 86400) / 3600
        val mins = (absSeconds % 3600) / 60
        val secs = absSeconds % 60

        val core = when {
            days > 0 -> "${days}天 ${"%02d".format(hours)}:${"%02d".format(mins)}:${"%02d".format(secs)}"
            else -> "${"%02d".format(hours)}:${"%02d".format(mins)}:${"%02d".format(secs)}"
        }
        return if (diff < 0L) "已逾期 $core" else core
    }

    fun nextRefreshDelayMillis(deadlineAt: Long, nowMillis: Long): Long? {
        val remaining = deadlineAt - nowMillis
        if (remaining <= 0L) return null
        return if (remaining <= HOUR_MILLIS) {
            1_000L - nowMillis % 1_000L
        } else {
            MINUTE_MILLIS - nowMillis % MINUTE_MILLIS
        }
    }

    fun formatLiveCountdown(deadlineAt: Long, nowMillis: Long): String {
        val remaining = deadlineAt - nowMillis
        if (remaining <= 0L) return "已逾期"
        return if (remaining <= HOUR_MILLIS) {
            formatDetailedCountdown(deadlineAt, nowMillis)
        } else {
            formatRemainingShort(deadlineAt, nowMillis)
        }
    }

    fun formatDeadlineFull(millis: Long): String =
        fullFormatter.format(Instant.ofEpochMilli(millis))

    fun formatDeadlineShort(millis: Long): String =
        shortFormatter.format(Instant.ofEpochMilli(millis))

    fun formatLogTime(millis: Long): String =
        logFormatter.format(Instant.ofEpochMilli(millis))

    fun formatOffsetLabel(offsetMinutes: Int): String = when {
        offsetMinutes >= 1440 && offsetMinutes % 1440 == 0 -> "提前 ${offsetMinutes / 1440} 天"
        offsetMinutes >= 60 && offsetMinutes % 60 == 0 -> "提前 ${offsetMinutes / 60} 小时"
        else -> "提前 ${offsetMinutes} 分钟"
    }
}
