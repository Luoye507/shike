package com.ddlradar.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.ParseSource
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.model.TaskType

@Entity(
    tableName = "platform_configs",
    indices = [
        Index(value = ["type"]),
        Index(value = ["packageName"])
    ]
)
data class PlatformConfigEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val type: PlatformType,
    val packageName: String = "",
    val hostApp: MiniProgramHost = MiniProgramHost.NONE,
    val targetUrlOrScheme: String = "",
    val matchKeywords: String = "",
    val colorHex: Long = 0xFF2563EB,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val listenNotifications: Boolean = true,
    val isChatApp: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun keywordList(): List<String> =
        matchKeywords
            .split(',', '，', ';', '；', '\n', '、')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    fun effectiveHostPackage(): String = when (type) {
        PlatformType.NATIVE_APP -> packageName
        PlatformType.MINI_PROGRAM -> hostApp.packageName.ifBlank { packageName }
        PlatformType.WEBSITE -> ""
    }
}

@Entity(
    tableName = "ddl_tasks",
    indices = [
        Index(value = ["status"]),
        Index(value = ["deadlineEpochMillis"]),
        Index(value = ["dedupFingerprint"]),
        Index(value = ["platformId"])
    ]
)
data class DdlTaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val platformId: Long? = null,
    val title: String,
    val courseName: String,
    val taskType: TaskType = TaskType.HOMEWORK,
    val deadlineEpochMillis: Long,
    val isDeadlineConfirmed: Boolean = true,
    val locationOrPlatform: String = "",
    val submissionRequirement: String = "",
    val sourcePlatformName: String = "手动录入",
    val sourcePlatformType: PlatformType = PlatformType.NATIVE_APP,
    val sourcePackageName: String = "",
    val sourceMiniProgramHost: MiniProgramHost = MiniProgramHost.NONE,
    val sourceNotificationKey: String = "",
    @ColumnInfo(defaultValue = "''")
    val sourceChatName: String = "",
    val sourceUrl: String = "",
    val rawMessage: String = "",
    val parseSource: ParseSource = ParseSource.MANUAL,
    val parseConfidence: Float = 1.0f,
    val dedupFingerprint: String = "",
    val status: TaskStatus = TaskStatus.PENDING,
    val strongReminderEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reminder_alarms",
    foreignKeys = [
        ForeignKey(
            entity = DdlTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["taskId"]),
        Index(value = ["triggerAtMillis"])
    ]
)
data class ReminderAlarmEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val taskId: Long,
    val triggerAtMillis: Long,
    val offsetMinutes: Int,
    val isStrongAlarm: Boolean,
    val isFired: Boolean = false
)

@Entity(
    tableName = "raw_notification_logs",
    indices = [
        Index(value = ["contentHash"]),
        Index(value = ["postedAtMillis"])
    ]
)
data class RawNotificationLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val content: String,
    val postedAtMillis: Long,
    val contentHash: String,
    val decision: LogDecision,
    val rejectReason: String = "",
    val linkedTaskId: Long? = null,
    val notificationKey: String = ""
)
