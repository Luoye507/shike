package com.ddlradar.app.data.backup

import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.ParseSource
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.model.TaskType
import com.ddlradar.app.data.prefs.ReminderSettings
import com.ddlradar.app.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class BackupRestoreSummary(
    val syncedPlatforms: Int,
    val importedTasks: Int,
    val skippedDuplicateTasks: Int
)

object BackupManager {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportToJson(container: AppContainer): String = withContext(Dispatchers.IO) {
        val platforms = container.platformRepository.getAll()
        val tasks = container.taskRepository.getAllTasksSync()
        val settings = container.settingsRepository.getSettingsSnapshot()

        val payload = BackupPayload(
            schemaVersion = 1,
            exportedAtMillis = System.currentTimeMillis(),
            chatWhitelistKeywords = settings.chatWhitelistKeywords,
            reminderSettings = ReminderBackupDto(
                defaultOffsetsMinutes = settings.reminderSettings.defaultOffsetsMinutes,
                strongReminderThresholdMinutes = settings.reminderSettings.strongReminderThresholdMinutes,
                globalStrongReminderEnabled = settings.reminderSettings.globalStrongReminderEnabled,
                notifyOnAutoCapture = settings.reminderSettings.notifyOnAutoCapture
            ),
            platforms = platforms.map { p ->
                PlatformBackupDto(
                    name = p.name,
                    type = p.type.name,
                    packageName = p.packageName,
                    hostApp = p.hostApp.name,
                    targetUrlOrScheme = p.targetUrlOrScheme,
                    matchKeywords = p.matchKeywords,
                    colorHex = p.colorHex,
                    isEnabled = p.isEnabled,
                    isBuiltIn = p.isBuiltIn,
                    listenNotifications = p.listenNotifications,
                    isChatApp = p.isChatApp
                )
            },
            tasks = tasks.map { t ->
                TaskBackupDto(
                    title = t.title,
                    courseName = t.courseName,
                    taskType = t.taskType.name,
                    deadlineEpochMillis = t.deadlineEpochMillis,
                    isDeadlineConfirmed = t.isDeadlineConfirmed,
                    locationOrPlatform = t.locationOrPlatform,
                    submissionRequirement = t.submissionRequirement,
                    sourcePlatformName = t.sourcePlatformName,
                    sourcePlatformType = t.sourcePlatformType.name,
                    sourcePackageName = t.sourcePackageName,
                    sourceMiniProgramHost = t.sourceMiniProgramHost.name,
                    sourceUrl = t.sourceUrl,
                    rawMessage = t.rawMessage,
                    parseSource = t.parseSource.name,
                    parseConfidence = t.parseConfidence,
                    dedupFingerprint = t.dedupFingerprint,
                    status = t.status.name,
                    strongReminderEnabled = t.strongReminderEnabled
                )
            }
        )
        json.encodeToString(BackupPayload.serializer(), payload)
    }

    suspend fun importFromJson(
        container: AppContainer,
        rawJson: String
    ): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.decodeFromString(BackupPayload.serializer(), rawJson)

            // 1. Restore reminder settings & whitelist (never touches user's encrypted API Key)
            payload.reminderSettings?.let { r ->
                container.settingsRepository.saveReminderSettings(
                    ReminderSettings(
                        defaultOffsetsMinutes = r.defaultOffsetsMinutes.ifEmpty { listOf(1440, 360, 60) },
                        strongReminderThresholdMinutes = r.strongReminderThresholdMinutes,
                        globalStrongReminderEnabled = r.globalStrongReminderEnabled,
                        notifyOnAutoCapture = r.notifyOnAutoCapture
                    )
                )
            }
            if (payload.chatWhitelistKeywords.isNotBlank()) {
                container.settingsRepository.saveChatWhitelistKeywords(payload.chatWhitelistKeywords)
            }

            // 2. Merge platforms (update matching built-in/custom configs or insert new custom ones)
            val existingPlatforms = container.platformRepository.getAll().toMutableList()
            val platformIdByName = mutableMapOf<String, Long>()
            var syncedPlatformCount = 0

            payload.platforms.forEach { dto ->
                val type = runCatching { PlatformType.valueOf(dto.type) }.getOrDefault(PlatformType.NATIVE_APP)
                val host = runCatching { MiniProgramHost.valueOf(dto.hostApp) }.getOrDefault(MiniProgramHost.NONE)
                val match = existingPlatforms.firstOrNull { existing ->
                    (dto.packageName.isNotBlank() && existing.packageName.equals(dto.packageName, ignoreCase = true) && existing.type == type) ||
                        (existing.name == dto.name && existing.type == type)
                }
                val savedId = if (match != null) {
                    val updated = match.copy(
                        hostApp = host,
                        targetUrlOrScheme = dto.targetUrlOrScheme.ifBlank { match.targetUrlOrScheme },
                        matchKeywords = dto.matchKeywords.ifBlank { match.matchKeywords },
                        colorHex = dto.colorHex,
                        isEnabled = dto.isEnabled,
                        listenNotifications = dto.listenNotifications,
                        isChatApp = dto.isChatApp
                    )
                    container.platformRepository.savePlatform(updated)
                } else {
                    val inserted = PlatformConfigEntity(
                        name = dto.name,
                        type = type,
                        packageName = dto.packageName,
                        hostApp = host,
                        targetUrlOrScheme = dto.targetUrlOrScheme,
                        matchKeywords = dto.matchKeywords,
                        colorHex = dto.colorHex,
                        isEnabled = dto.isEnabled,
                        isBuiltIn = false,
                        listenNotifications = dto.listenNotifications,
                        isChatApp = dto.isChatApp
                    )
                    container.platformRepository.savePlatform(inserted)
                }
                platformIdByName["${type.name}|${dto.name}"] = savedId
                syncedPlatformCount++
            }

            // 3. Restore tasks (deduplicate by fingerprint or course+title+deadline)
            val existingTasks = container.taskRepository.getAllTasksSync()
            val existingFingerprints = existingTasks.mapNotNull { it.dedupFingerprint.takeIf(String::isNotBlank) }.toMutableSet()
            val existingKeys = existingTasks.map { "${it.courseName}|${it.title}|${it.deadlineEpochMillis}" }.toMutableSet()

            var importedTasks = 0
            var skippedDuplicates = 0

            payload.tasks.forEach { dto ->
                val dedupKey = "${dto.courseName}|${dto.title}|${dto.deadlineEpochMillis}"
                val isDup = (dto.dedupFingerprint.isNotBlank() && dto.dedupFingerprint in existingFingerprints) ||
                    dedupKey in existingKeys
                if (isDup) {
                    skippedDuplicates++
                    return@forEach
                }

                val pType = runCatching { PlatformType.valueOf(dto.sourcePlatformType) }.getOrDefault(PlatformType.NATIVE_APP)
                val taskEntity = DdlTaskEntity(
                    platformId = platformIdByName["${pType.name}|${dto.sourcePlatformName}"],
                    title = dto.title,
                    courseName = dto.courseName,
                    taskType = runCatching { TaskType.valueOf(dto.taskType) }.getOrDefault(TaskType.OTHER),
                    deadlineEpochMillis = dto.deadlineEpochMillis,
                    isDeadlineConfirmed = dto.isDeadlineConfirmed,
                    locationOrPlatform = dto.locationOrPlatform,
                    submissionRequirement = dto.submissionRequirement,
                    sourcePlatformName = dto.sourcePlatformName,
                    sourcePlatformType = pType,
                    sourcePackageName = dto.sourcePackageName,
                    sourceMiniProgramHost = runCatching { MiniProgramHost.valueOf(dto.sourceMiniProgramHost) }.getOrDefault(MiniProgramHost.NONE),
                    sourceUrl = dto.sourceUrl,
                    rawMessage = dto.rawMessage,
                    parseSource = runCatching { ParseSource.valueOf(dto.parseSource) }.getOrDefault(ParseSource.MANUAL),
                    parseConfidence = dto.parseConfidence,
                    dedupFingerprint = dto.dedupFingerprint,
                    status = runCatching { TaskStatus.valueOf(dto.status) }.getOrDefault(TaskStatus.PENDING),
                    strongReminderEnabled = dto.strongReminderEnabled
                )
                container.taskRepository.saveTask(taskEntity)
                if (dto.dedupFingerprint.isNotBlank()) existingFingerprints += dto.dedupFingerprint
                existingKeys += dedupKey
                importedTasks++
            }

            container.reminderScheduler.rebuildAllActiveTaskAlarms()
            BackupRestoreSummary(
                syncedPlatforms = syncedPlatformCount,
                importedTasks = importedTasks,
                skippedDuplicateTasks = skippedDuplicates
            )
        }
    }

    @Serializable
    private data class BackupPayload(
        val schemaVersion: Int = 1,
        val exportedAtMillis: Long = 0L,
        val chatWhitelistKeywords: String = "",
        val reminderSettings: ReminderBackupDto? = null,
        val platforms: List<PlatformBackupDto> = emptyList(),
        val tasks: List<TaskBackupDto> = emptyList()
    )

    @Serializable
    private data class ReminderBackupDto(
        val defaultOffsetsMinutes: List<Int> = listOf(1440, 360, 60),
        val strongReminderThresholdMinutes: Int = 120,
        val globalStrongReminderEnabled: Boolean = true,
        val notifyOnAutoCapture: Boolean = true
    )

    @Serializable
    private data class PlatformBackupDto(
        val name: String,
        val type: String,
        val packageName: String = "",
        val hostApp: String = "NONE",
        val targetUrlOrScheme: String = "",
        val matchKeywords: String = "",
        val colorHex: Long = 0xFF2563EB,
        val isEnabled: Boolean = true,
        val isBuiltIn: Boolean = false,
        val listenNotifications: Boolean = true,
        val isChatApp: Boolean = false
    )

    @Serializable
    private data class TaskBackupDto(
        val title: String,
        val courseName: String,
        val taskType: String = "HOMEWORK",
        val deadlineEpochMillis: Long,
        val isDeadlineConfirmed: Boolean = true,
        val locationOrPlatform: String = "",
        val submissionRequirement: String = "",
        val sourcePlatformName: String = "手动录入",
        val sourcePlatformType: String = "NATIVE_APP",
        val sourcePackageName: String = "",
        val sourceMiniProgramHost: String = "NONE",
        val sourceUrl: String = "",
        val rawMessage: String = "",
        val parseSource: String = "MANUAL",
        val parseConfidence: Float = 1.0f,
        val dedupFingerprint: String = "",
        val status: String = "PENDING",
        val strongReminderEnabled: Boolean = true
    )
}
