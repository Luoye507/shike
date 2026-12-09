package com.ddlradar.app.data.backup

import androidx.room.withTransaction
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.*
import com.ddlradar.app.data.prefs.ReminderSettings
import com.ddlradar.app.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class BackupRestoreSummary(val syncedPlatforms: Int, val importedTasks: Int, val skippedDuplicateTasks: Int)

object BackupManager {
    private const val CURRENT_SCHEMA_VERSION = 1
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun exportToJson(container: AppContainer): String = withContext(Dispatchers.IO) {
        val settings = container.settingsRepository.getSettingsSnapshot()
        encodeBackup(BackupPayload(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            exportedAtMillis = System.currentTimeMillis(),
            chatWhitelistKeywords = settings.chatWhitelistKeywords,
            reminderSettings = ReminderBackupDto(settings.reminderSettings.defaultOffsetsMinutes,
                settings.reminderSettings.strongReminderThresholdMinutes, settings.reminderSettings.globalStrongReminderEnabled,
                settings.reminderSettings.notifyOnAutoCapture),
            platforms = container.platformRepository.getAll().map { p -> PlatformBackupDto(
                p.name, p.type.name, p.packageName, p.hostApp.name, p.targetUrlOrScheme, p.matchKeywords, p.colorHex,
                p.isEnabled, p.isBuiltIn, p.listenNotifications, p.isChatApp) },
            tasks = container.taskRepository.getAllTasksSync().map(TaskBackupDto::fromEntity)
        ))
    }

    suspend fun importFromJson(container: AppContainer, rawJson: String): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        val payload = try { decodeBackup(rawJson) }
        catch (e: Exception) { return@withContext Result.failure(e) }
        try {
            val result = container.database.withTransaction {
                val platforms = container.database.platformDao()
                val tasks = container.database.ddlTaskDao()
                val existingPlatforms = platforms.getAll()
                val ids = mutableMapOf<String, Long>()
                var synced = 0
                payload.platforms.forEach { dto ->
                    val type = enumValue<PlatformType>("platforms.type", dto.type)
                    val host = enumValue<MiniProgramHost>("platforms.hostApp", dto.hostApp)
                    val match = existingPlatforms.firstOrNull { it.type == type &&
                        ((dto.packageName.isNotBlank() && it.packageName.equals(dto.packageName, true)) || it.name == dto.name) }
                    val id = if (match != null) {
                        platforms.update(match.copy(hostApp = host, targetUrlOrScheme = dto.targetUrlOrScheme.ifBlank { match.targetUrlOrScheme },
                            matchKeywords = dto.matchKeywords.ifBlank { match.matchKeywords }, colorHex = dto.colorHex, isEnabled = dto.isEnabled,
                            listenNotifications = dto.listenNotifications, isChatApp = dto.isChatApp)); match.id
                    } else platforms.insert(PlatformConfigEntity(name = dto.name, type = type, packageName = dto.packageName,
                        hostApp = host, targetUrlOrScheme = dto.targetUrlOrScheme, matchKeywords = dto.matchKeywords,
                        colorHex = dto.colorHex, isEnabled = dto.isEnabled, isBuiltIn = false,
                        listenNotifications = dto.listenNotifications, isChatApp = dto.isChatApp))
                    ids["${type.name}|${dto.name}"] = id
                    synced++
                }
                val old = tasks.getAllSync()
                val fingerprints = old.mapNotNull { it.dedupFingerprint.takeIf(String::isNotBlank) }.toMutableSet()
                val keys = old.map { "${it.courseName}|${it.title}|${it.deadlineEpochMillis}" }.toMutableSet()
                var imported = 0; var skipped = 0
                payload.tasks.forEach { dto ->
                    val key = "${dto.courseName}|${dto.title}|${dto.deadlineEpochMillis}"
                    if ((dto.dedupFingerprint.isNotBlank() && dto.dedupFingerprint in fingerprints) || key in keys) skipped++
                    else {
                        val type = enumValue<PlatformType>("tasks.sourcePlatformType", dto.sourcePlatformType)
                        tasks.insert(dto.toEntity(ids["${type.name}|${dto.sourcePlatformName}"]))
                        if (dto.dedupFingerprint.isNotBlank()) fingerprints += dto.dedupFingerprint
                        keys += key; imported++
                    }
                }
                BackupRestoreSummary(synced, imported, skipped)
            }
            payload.reminderSettings?.let { r -> container.settingsRepository.saveReminderSettings(ReminderSettings(
                r.defaultOffsetsMinutes.ifEmpty { listOf(1440, 360, 60) }, r.strongReminderThresholdMinutes,
                r.globalStrongReminderEnabled, r.notifyOnAutoCapture)) }
            if (payload.chatWhitelistKeywords.isNotBlank()) container.settingsRepository.saveChatWhitelistKeywords(payload.chatWhitelistKeywords)
            container.reminderScheduler.rebuildAllActiveTaskAlarms()
            Result.success(result)
        } catch (e: Exception) { Result.failure(e) }
    }

    internal fun validateBackup(rawJson: String) {
        decodeBackup(rawJson)
    }

    internal fun encodeBackup(payload: BackupPayload): String =
        json.encodeToString(BackupPayload.serializer(), payload)

    internal fun decodeBackup(rawJson: String): BackupPayload =
        json.decodeFromString(BackupPayload.serializer(), rawJson).also(::validatePayload)

    private fun validatePayload(p: BackupPayload) {
        require(p.schemaVersion != null && p.schemaVersion in 1..CURRENT_SCHEMA_VERSION) {
            "Unsupported schemaVersion: ${p.schemaVersion}; supported range is 1..$CURRENT_SCHEMA_VERSION"
        }
        p.platforms.forEachIndexed { i, d ->
            require(d.name.isNotBlank()) { "platforms[$i].name is required" }
            enumValue<PlatformType>("platforms[$i].type", d.type); enumValue<MiniProgramHost>("platforms[$i].hostApp", d.hostApp)
        }
        p.tasks.forEachIndexed { i, d ->
            require(d.title.isNotBlank()) { "tasks[$i].title is required" }; require(d.courseName.isNotBlank()) { "tasks[$i].courseName is required" }
            enumValue<TaskType>("tasks[$i].taskType", d.taskType); enumValue<PlatformType>("tasks[$i].sourcePlatformType", d.sourcePlatformType)
            enumValue<MiniProgramHost>("tasks[$i].sourceMiniProgramHost", d.sourceMiniProgramHost); enumValue<ParseSource>("tasks[$i].parseSource", d.parseSource)
            enumValue<TaskStatus>("tasks[$i].status", d.status)
        }
    }

    private inline fun <reified T : Enum<T>> enumValue(field: String, value: String): T = try { enumValueOf<T>(value) }
    catch (e: IllegalArgumentException) { throw IllegalArgumentException("Invalid $field: '$value'", e) }

    @Serializable internal data class BackupPayload(val schemaVersion: Int? = null, val exportedAtMillis: Long = 0L,
        val chatWhitelistKeywords: String = "", val reminderSettings: ReminderBackupDto? = null,
        val platforms: List<PlatformBackupDto> = emptyList(), val tasks: List<TaskBackupDto> = emptyList())
    @Serializable internal data class ReminderBackupDto(val defaultOffsetsMinutes: List<Int> = listOf(1440,360,60),
        val strongReminderThresholdMinutes: Int = 120, val globalStrongReminderEnabled: Boolean = true, val notifyOnAutoCapture: Boolean = true)
    @Serializable internal data class PlatformBackupDto(val name: String, val type: String, val packageName: String = "",
        val hostApp: String = "NONE", val targetUrlOrScheme: String = "", val matchKeywords: String = "", val colorHex: Long = 0xFF2563EB,
        val isEnabled: Boolean = true, val isBuiltIn: Boolean = false, val listenNotifications: Boolean = true, val isChatApp: Boolean = false)
    @Serializable internal data class TaskBackupDto(val title: String, val courseName: String, val taskType: String = "HOMEWORK",
        val deadlineEpochMillis: Long, val isDeadlineConfirmed: Boolean = true, val locationOrPlatform: String = "",
        val submissionRequirement: String = "", val sourcePlatformName: String = "手动录入", val sourcePlatformType: String = "NATIVE_APP",
        val sourcePackageName: String = "", val sourceMiniProgramHost: String = "NONE", val sourceUrl: String = "", val rawMessage: String = "",
        val parseSource: String = "MANUAL", val parseConfidence: Float = 1f, val dedupFingerprint: String = "", val status: String = "PENDING",
        val strongReminderEnabled: Boolean = true, val sourceChatName: String = "") {
        fun toEntity(platformId: Long? = null): DdlTaskEntity = DdlTaskEntity(
            platformId = platformId, title = title, courseName = courseName,
            taskType = enumValue("tasks.taskType", taskType), deadlineEpochMillis = deadlineEpochMillis,
            isDeadlineConfirmed = isDeadlineConfirmed, locationOrPlatform = locationOrPlatform,
            submissionRequirement = submissionRequirement, sourcePlatformName = sourcePlatformName,
            sourcePlatformType = enumValue("tasks.sourcePlatformType", sourcePlatformType),
            sourcePackageName = sourcePackageName, sourceMiniProgramHost = enumValue("tasks.sourceMiniProgramHost", sourceMiniProgramHost),
            sourceUrl = sourceUrl, sourceChatName = sourceChatName, rawMessage = rawMessage,
            parseSource = enumValue("tasks.parseSource", parseSource), parseConfidence = parseConfidence,
            dedupFingerprint = dedupFingerprint, status = enumValue("tasks.status", status), strongReminderEnabled = strongReminderEnabled
        )

        companion object {
            fun fromEntity(t: DdlTaskEntity): TaskBackupDto = TaskBackupDto(
                t.title, t.courseName, t.taskType.name, t.deadlineEpochMillis, t.isDeadlineConfirmed, t.locationOrPlatform,
                t.submissionRequirement, t.sourcePlatformName, t.sourcePlatformType.name, t.sourcePackageName,
                t.sourceMiniProgramHost.name, t.sourceUrl, t.rawMessage, t.parseSource.name, t.parseConfidence,
                t.dedupFingerprint, t.status.name, t.strongReminderEnabled, t.sourceChatName
            )
        }
    }
}
